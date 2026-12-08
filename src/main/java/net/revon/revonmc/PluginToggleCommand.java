package net.revon.revonmc;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** /offpl (hide = true) and /onpl (hide = false). */
public final class PluginToggleCommand implements CommandExecutor, TabCompleter {

    private final RevonMC plugin;
    private final boolean hide;

    public PluginToggleCommand(RevonMC plugin, boolean hide) {
        this.plugin = plugin;
        this.hide = hide;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("revon.plugins")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        plugin.data().setPluginsHidden(hide);
        plugin.send(sender, hide ? "plugins-hidden" : "plugins-shown");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
