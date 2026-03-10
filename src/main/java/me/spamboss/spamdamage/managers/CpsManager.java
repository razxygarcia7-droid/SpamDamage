package me.spamboss.spamdamage.managers;

import me.spamboss.spamdamage.SpamDamage;
import me.spamboss.spamdamage.config.PluginConfig;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Gestiona el CPS de cada jugador de forma eficiente:
 *
 *  - HashMap (no ConcurrentHashMap): EntityDamageByEntityEvent siempre
 *    corre en el hilo principal de Bukkit, no necesitamos overhead de concurrencia.
 *
 *  - ArrayDeque en lugar de LinkedList:
 *      · ArrayDeque es ~2x más rápido para operaciones de cola (respaldado por array).
 *      · long[] en vez de Long evita autoboxing (Long ocupa ~16 bytes en heap;
 *        long primitivo ocupa 8 bytes sin wrapper de objeto).
 *
 *  - Tarea de limpieza periódica: elimina entradas de jugadores inactivos
 *    cada 2 segundos para evitar fugas de memoria en servidores con mucho flujo.
 *
 *  - Sin lecturas de FileConfiguration: usa PluginConfig cacheado.
 */
public class CpsManager {

    // UUID → timestamps de ataques dentro de la ventana actual (en ms)
    private final Map<UUID, ArrayDeque<long[]>> clickMap = new HashMap<>(64);

    // Referencia al config cacheado (nunca toca FileConfiguration en combate)
    private PluginConfig config;

    // Tarea de limpieza periódica de entradas inactivas
    private BukkitTask cleanupTask;

    public CpsManager(SpamDamage plugin, PluginConfig config) {
        this.config = config;
        scheduleCleanup(plugin);
    }

    /** Llamado desde /sd reload para actualizar la referencia al config. */
    public void reloadConfig(PluginConfig newConfig) {
        this.config = newConfig;
    }

    /**
     * Registra un ataque y devuelve el CPS resultante.
     * Llamado en el hilo principal → no necesita sincronización.
     *
     * Complejidad amortizada: O(k) donde k = clicks expirados a limpiar.
     * En la práctica casi siempre O(1).
     */
    public int registerClick(UUID uuid) {
        long now = System.currentTimeMillis();
        long cutoff = now - config.cpsWindowMs;

        ArrayDeque<long[]> deque = clickMap.computeIfAbsent(uuid, k -> new ArrayDeque<>(32));

        // Eliminar clicks expirados del frente
        while (!deque.isEmpty() && deque.peekFirst()[0] < cutoff) {
            deque.pollFirst();
        }

        // Agregar el click actual
        deque.addLast(new long[]{now});

        return deque.size();
    }

    /**
     * Obtiene el CPS actual sin registrar un nuevo click (para /sd stats).
     */
    public int getCps(UUID uuid) {
        ArrayDeque<long[]> deque = clickMap.get(uuid);
        if (deque == null || deque.isEmpty()) return 0;

        long cutoff = System.currentTimeMillis() - config.cpsWindowMs;
        while (!deque.isEmpty() && deque.peekFirst()[0] < cutoff) {
            deque.pollFirst();
        }
        return deque.size();
    }

    /** Elimina los datos de un jugador al desconectarse. */
    public void removePlayer(UUID uuid) {
        clickMap.remove(uuid);
    }

    /** Limpia todo al desactivar el plugin. */
    public void cleanup() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
        }
        clickMap.clear();
    }

    /**
     * Tarea periódica que elimina entradas de jugadores cuyo último
     * ataque fue hace más de 2x la ventana de CPS.
     * Corre cada 40 ticks (2 segundos) en el hilo principal.
     */
    private void scheduleCleanup(SpamDamage plugin) {
        cleanupTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            long cutoff = System.currentTimeMillis() - (config.cpsWindowMs * 2);
            Iterator<Map.Entry<UUID, ArrayDeque<long[]>>> it = clickMap.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                var deque = entry.getValue();
                // Si el deque está vacío o el último click fue antes del cutoff → inactivo
                if (deque.isEmpty() || deque.peekLast()[0] < cutoff) {
                    it.remove();
                }
            }
        }, 40L, 40L);
    }
}
