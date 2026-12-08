package net.revon.revonmc;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Locale;

public final class AntiSpamCommand implements CommandExecutor, TabCompleter {

    private final RevonMC plugin;

    public AntiSpamCommand(RevonMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("revon.antispam")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        if (args.length != 1) {
            plugin.send(sender, "antispam-usage");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                plugin.data().setAntiSpamEnabled(true);
                plugin.send(sender, "antispam-on");
            }
            case "off" -> {
                plugin.data().setAntiSpamEnabled(false);
                plugin.send(sender, "antispam-off");
            }
            default -> plugin.send(sender, "antispam-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String typed = args[0].toLowerCase(Locale.ROOT);
            return List.of("on", "off").stream().filter(s -> s.startsWith(typed)).toList();
        }
        return List.of();
    }
}
