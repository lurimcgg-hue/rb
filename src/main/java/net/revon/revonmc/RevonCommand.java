package net.revon.revonmc;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Locale;

public final class RevonCommand implements CommandExecutor, TabCompleter {

    private final RevonMC plugin;

    public RevonCommand(RevonMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("revon.admin")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            plugin.reloadAll();
            plugin.send(sender, "reloaded");
        } else if (sub.equals("webhooktest")) {
            plugin.webhook().sendKick("Test", sender.getName(), Text.smallCaps("webhook test"));
            plugin.send(sender, "webhook-test");
        } else {
            sender.sendMessage("RevonMC v" + plugin.getPluginMeta().getVersion()
                    + " - /revon reload | /revon webhooktest");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return List.of("reload", "webhooktest").stream().filter(s -> s.startsWith(typed)).toList();
    }
}
