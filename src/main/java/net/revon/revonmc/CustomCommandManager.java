package net.revon.revonmc;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Registers / unregisters the commands of custom-commands.yml (no restart needed). */
public final class CustomCommandManager {

    private static final Pattern LABEL = Pattern.compile("[a-z0-9_-]{1,32}");

    private final RevonMC plugin;
    private final List<CustomCommand> registered = new ArrayList<>();
    private final List<String> addedPermissions = new ArrayList<>();

    public CustomCommandManager(RevonMC plugin) {
        this.plugin = plugin;
    }

    public void load() {
        unload();
        FileConfiguration cfg = plugin.cfg("custom-commands");
        if (!cfg.getBoolean("enabled", true)) {
            return;
        }
        ConfigurationSection section = cfg.getConfigurationSection("commands");
        if (section == null) {
            return;
        }
        CommandMap map = plugin.getServer().getCommandMap();
        PluginManager pm = plugin.getServer().getPluginManager();

        for (String name : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(name);
            String label = name.toLowerCase(Locale.ROOT);
            if (s == null || !LABEL.matcher(label).matches()) {
                plugin.getLogger().warning("Custom command '" + name + "' skipped (use a-z 0-9 _ - only).");
                continue;
            }
            CustomCommand command = CustomCommand.create(plugin, label, s);
            if (command == null) {
                continue;
            }
            String node = command.getPermission();
            if (node != null && pm.getPermission(node) == null) {
                PermissionDefault def = PermissionDefault.getByName(s.getString("permission-default", "op"));
                pm.addPermission(new Permission(node, def != null ? def : PermissionDefault.OP));
                addedPermissions.add(node);
            }
            if (!map.register("revonmc", command)) {
                plugin.getLogger().warning("/" + label + " is already used by another plugin; "
                        + "yours is available as /revonmc:" + label);
            }
            registered.add(command);
        }
        refreshPlayers();
    }

    public void unload() {
        if (registered.isEmpty() && addedPermissions.isEmpty()) {
            return;
        }
        CommandMap map = plugin.getServer().getCommandMap();
        for (CustomCommand command : registered) {
            command.unregister(map);
        }
        map.getKnownCommands().values().removeIf(command -> command instanceof CustomCommand);
        registered.clear();

        PluginManager pm = plugin.getServer().getPluginManager();
        for (String node : addedPermissions) {
            pm.removePermission(node);
        }
        addedPermissions.clear();
        refreshPlayers();
    }

    private void refreshPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateCommands();
        }
    }
}
