package me.spamboss.spamdamage;

import me.spamboss.spamdamage.commands.SpamDamageCommand;
import me.spamboss.spamdamage.config.PluginConfig;
import me.spamboss.spamdamage.listeners.AttackListener;
import me.spamboss.spamdamage.managers.CpsManager;
import org.bukkit.plugin.java.JavaPlugin;

public class SpamDamage extends JavaPlugin {

    private static SpamDamage instance;
    private PluginConfig pluginConfig;
    private CpsManager cpsManager;
    private AttackListener attackListener;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();

        // Cargar config cacheado (una sola lectura de disco)
        pluginConfig = new PluginConfig(this);

        // Inicializar managers y listeners con el config cacheado
        cpsManager = new CpsManager(this, pluginConfig);
        attackListener = new AttackListener(this);

        getServer().getPluginManager().registerEvents(attackListener, this);
        getCommand("spamdamage").setExecutor(new SpamDamageCommand(this));

        getLogger().info("╔════════════════════════════╗");
        getLogger().info("║  SpamDamage v2.0 activado  ║");
        getLogger().info("║  Spam = Más daño. GG.       ║");
        getLogger().info("╚════════════════════════════╝");

        if (pluginConfig.disableAttackCooldown) {
            getLogger().info("✔ Cooldown de ataque DESACTIVADO (modo 1.8)");
        }
    }

    @Override
    public void onDisable() {
        if (cpsManager != null) cpsManager.cleanup();
        getLogger().info("SpamDamage desactivado.");
    }

    /**
     * Recarga la config y propaga el nuevo estado a todos los componentes.
     * Solo lee el disco una vez y actualiza referencias sin reiniciar nada.
     */
    public void reloadPluginConfig() {
        reloadConfig();
        pluginConfig = new PluginConfig(this);
        cpsManager.reloadConfig(pluginConfig);
        attackListener.reloadConfig(pluginConfig);
    }

    public static SpamDamage getInstance() { return instance; }
    public PluginConfig getPluginConfig()  { return pluginConfig; }
    public CpsManager getCpsManager()      { return cpsManager; }
}
