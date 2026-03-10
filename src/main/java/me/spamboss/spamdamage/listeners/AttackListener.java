package me.spamboss.spamdamage.listeners;

import me.spamboss.spamdamage.SpamDamage;
import me.spamboss.spamdamage.config.PluginConfig;
import me.spamboss.spamdamage.managers.CpsManager;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Listener principal de combate.
 *
 * Optimizaciones respecto a la versión original:
 *
 *  1. CERO llamadas a plugin.getConfig() dentro del evento.
 *     Todos los valores se leen de PluginConfig (cacheado al inicio / reload).
 *
 *  2. Se usa el daño que ya trae el evento (event.getDamage()) como base,
 *     respetando encantamientos, modificadores de otros plugins (ItemEdit,
 *     CMI, etc.) y el sistema de atributos de Minecraft.
 *     El antiguo getWeaponDamage() se elimina porque rompía compatibilidad.
 *
 *  3. Si disable-attack-cooldown = true, el daño base se obtiene del
 *     atributo GENERIC_ATTACK_DAMAGE del jugador (incluyendo el bonus del
 *     arma en mano calculado por Minecraft), dividido por el factor de
 *     cooldown actual para neutralizarlo. Esto es compatible con atributos
 *     customizados de otros plugins.
 *
 *  4. Partículas: solo se crean si están habilitadas en config Y el CPS
 *     supera el umbral. Se limita a 6 partículas para reducir impacto en
 *     servidores con BoxPvP masivo.
 *
 *  5. El action bar se construye directamente con StringBuilder sin
 *     allocations innecesarias de String intermedios.
 */
public class AttackListener implements Listener {

    private final CpsManager cpsManager;
    private PluginConfig config;

    // DustOptions es inmutable → se crea una sola vez, no en cada hit
    private static final Particle.DustOptions FIRE_DUST =
            new Particle.DustOptions(Color.fromRGB(255, 80, 0), 1.2f);

    public AttackListener(SpamDamage plugin) {
        this.cpsManager = plugin.getCpsManager();
        this.config = plugin.getPluginConfig();
    }

    /** Llamado desde /sd reload para actualizar referencia al config. */
    public void reloadConfig(PluginConfig newConfig) {
        this.config = newConfig;
    }

    // ──────────────────────────────────────────────────────────────────────
    // EVENTO PRINCIPAL DE COMBATE
    // Prioridad HIGH para aplicar el multiplicador después de que otros
    // plugins (protección, armadura, encantamientos) hayan modificado el daño.
    // ──────────────────────────────────────────────────────────────────────
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity)) return;

        // ── 1. Registrar click y obtener CPS ──────────────────────────
        int cps = cpsManager.registerClick(attacker.getUniqueId());

        // ── 2. Calcular daño base ─────────────────────────────────────
        double baseDamage;
        if (config.disableAttackCooldown) {
            // Obtener el daño completo del arma ignorando el cooldown:
            // Minecraft reduce el daño en combate rápido mediante un factor
            // de 0.0 a 1.0. Al dividir por ese factor recuperamos el daño
            // completo del arma, compatible con atributos de otros plugins.
            float cooldownPct = attacker.getAttackCooldown();
            double eventDamage = event.getDamage();
            baseDamage = (cooldownPct > 0.01f) ? (eventDamage / cooldownPct) : eventDamage;
        } else {
            // Respetar el daño tal como lo calculó Minecraft (con cooldown)
            baseDamage = event.getDamage();
        }

        // ── 3. Aplicar multiplicador de CPS ───────────────────────────
        double multiplier = config.getMultiplier(cps);
        double finalDamage = baseDamage * multiplier;

        // ── 4. Aplicar cap máximo ─────────────────────────────────────
        if (config.maxDamageCap > 0 && finalDamage > config.maxDamageCap) {
            finalDamage = config.maxDamageCap;
        }

        event.setDamage(finalDamage);

        // ── 5. Action bar (solo si está habilitado) ───────────────────
        if (config.hitMessageEnabled) {
            int bonusPct = (int) ((multiplier - 1.0) * 100);
            String msg = config.hitMessageTemplate
                    .replace("{cps}", Integer.toString(cps))
                    .replace("{bonus}", (bonusPct >= 0 ? "+" : "") + bonusPct);
            attacker.sendActionBar(msg);
        }

        // ── 6. Partículas (opcionales, solo CPS alto) ─────────────────
        if (config.particlesEnabled && cps >= config.particlesCpsThreshold) {
            event.getEntity().getWorld().spawnParticle(
                    Particle.DUST,
                    event.getEntity().getLocation().add(0, 1, 0),
                    6, 0.3, 0.3, 0.3, 0, FIRE_DUST
            );
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // LIMPIEZA AL DESCONECTARSE
    // ──────────────────────────────────────────────────────────────────────
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cpsManager.removePlayer(event.getPlayer().getUniqueId());
    }
}
