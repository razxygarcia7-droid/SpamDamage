package me.spamboss.spamdamage.config;

import me.spamboss.spamdamage.SpamDamage;
import org.bukkit.ChatColor;

import java.util.TreeMap;

/**
 * Caché de configuración. Lee el config.yml UNA sola vez al iniciar
 * o al ejecutar /sd reload. El listener de combate nunca toca FileConfiguration.
 */
public class PluginConfig {

    // ── Campos públicos finales (leídos en combate sin ningún overhead) ──
    public final boolean disableAttackCooldown;
    public final long    cpsWindowMs;
    public final double  maxDamageCap;
    public final boolean hitMessageEnabled;
    public final String  hitMessageTemplate;   // ya con colores traducidos
    public final boolean particlesEnabled;
    public final int     particlesCpsThreshold;

    /**
     * TreeMap inmutable: cpsMinimo → multiplicador.
     * Se usa con floorEntry(cps) para lookup O(log n).
     */
    public final TreeMap<Integer, Double> damageTiers;

    public PluginConfig(SpamDamage plugin) {
        var cfg = plugin.getConfig();

        disableAttackCooldown  = cfg.getBoolean("disable-attack-cooldown", true);
        cpsWindowMs            = cfg.getLong("cps-window-ms", 1000L);
        maxDamageCap           = cfg.getDouble("max-damage-cap", 18.0);
        particlesEnabled       = cfg.getBoolean("high-cps-particles", true);
        particlesCpsThreshold  = cfg.getInt("particles-cps-threshold", 13);

        String rawMsg = cfg.getString("hit-message", "");
        hitMessageEnabled  = rawMsg != null && !rawMsg.isEmpty();
        hitMessageTemplate = hitMessageEnabled
                ? ChatColor.translateAlternateColorCodes('&', rawMsg)
                : "";

        // ── Cargar tiers de daño ────────────────────────────────────────
        damageTiers = new TreeMap<>();
        var section = cfg.getConfigurationSection("damage-tiers");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    damageTiers.put(Integer.parseInt(key), section.getDouble(key));
                } catch (NumberFormatException ignored) {
                    plugin.getLogger().warning("damage-tiers: clave inválida '" + key + "', ignorada.");
                }
            }
        }

        if (damageTiers.isEmpty()) {
            // Fallback seguro: sin modificación de daño
            plugin.getLogger().warning("No se encontraron damage-tiers en config.yml. Usando x1.0 para todo.");
            damageTiers.put(1, 1.0);
        }
    }

    /**
     * Lookup O(log n) del multiplicador de daño para el CPS dado.
     * Llamado en cada hit → debe ser lo más rápido posible.
     */
    public double getMultiplier(int cps) {
        var entry = damageTiers.floorEntry(cps);
        if (entry == null) return damageTiers.firstEntry().getValue();
        return entry.getValue();
    }
}
