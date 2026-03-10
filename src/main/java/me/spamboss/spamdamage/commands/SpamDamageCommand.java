package me.spamboss.spamdamage.commands;

import me.spamboss.spamdamage.SpamDamage;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class SpamDamageCommand implements CommandExecutor {

    private final SpamDamage plugin;

    public SpamDamageCommand(SpamDamage plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        if (!sender.hasPermission("spamdamage.admin")) {
            sender.sendMessage(ChatColor.RED + "No tienes permiso para usar este comando.");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase()) {

            case "reload" -> {
                plugin.reloadPluginConfig();
                sender.sendMessage(ChatColor.GREEN + "✔ Configuración de SpamDamage recargada.");
            }

            case "stats" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ChatColor.RED + "Solo jugadores pueden ver sus stats.");
                    return true;
                }
                var cfg = plugin.getPluginConfig();
                int cps = plugin.getCpsManager().getCps(player.getUniqueId());
                double mult = cfg.getMultiplier(cps);
                int bonusPct = (int) ((mult - 1.0) * 100);

                player.sendMessage(ChatColor.GOLD + "═══ SpamDamage Stats ═══");
                player.sendMessage(ChatColor.YELLOW + "CPS actual: "       + ChatColor.WHITE + cps);
                player.sendMessage(ChatColor.YELLOW + "Multiplicador: "    + ChatColor.WHITE + String.format("x%.2f", mult));
                player.sendMessage(ChatColor.YELLOW + "Bonus de daño: "    + ChatColor.WHITE + (bonusPct >= 0 ? "+" : "") + bonusPct + "%");
                player.sendMessage(ChatColor.YELLOW + "Cooldown off: "     + (cfg.disableAttackCooldown ? ChatColor.GREEN + "Sí" : ChatColor.RED + "No"));
                player.sendMessage(ChatColor.YELLOW + "Partículas: "       + (cfg.particlesEnabled ? ChatColor.GREEN + "Sí (≥" + cfg.particlesCpsThreshold + " CPS)" : ChatColor.RED + "No"));
            }

            default -> sendHelp(sender, label);
        }

        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(ChatColor.GOLD + "═══ SpamDamage Comandos ═══");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " reload " + ChatColor.WHITE + "- Recarga la config sin reiniciar");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " stats  " + ChatColor.WHITE + "- Ver tu CPS y multiplicador actual");
    }
}
