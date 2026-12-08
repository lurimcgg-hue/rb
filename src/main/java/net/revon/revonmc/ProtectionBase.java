package net.revon.revonmc;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Shared logic of AntiOP and AntiCmd: on/off, status, whitelist and banning. */
public abstract class ProtectionBase implements CommandExecutor, TabCompleter, Listener {

    private static final Pattern ID = Pattern.compile(
            "[A-Za-z0-9_.]{1,32}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    protected final RevonMC plugin;
    protected final String key;
    protected boolean enabled;
    protected final Set<String> whitelist = new HashSet<>();

    protected ProtectionBase(RevonMC plugin, String key) {
        this.plugin = plugin;
        this.key = key;
    }

    public void reload() {
        FileConfiguration c = plugin.cfg(key);
        enabled = c.getBoolean("enabled", true);
        whitelist.clear();
        for (String id : c.getStringList("whitelist")) {
            whitelist.add(id.toLowerCase(Locale.ROOT));
        }
        onReload(c);
    }

    protected void onReload(FileConfiguration c) {
    }

    /** Whitelisted by name or by UUID. */
    public boolean isWhitelisted(Player player) {
        return whitelist.contains(player.getName().toLowerCase(Locale.ROOT))
                || whitelist.contains(player.getUniqueId().toString());
    }

    protected void punish(Player player, String reason, String attempted) {
        FileConfiguration c = plugin.cfg(key);
        plugin.dispatchKick(player.getName(), c.getString("kick-command", "kick {player} {reason}"), reason);
        plugin.webhook().sendKick(key.equals("antiop") ? "AntiOP" : "AntiCMD", player.getName(), reason);
        plugin.getLogger().warning(player.getName() + " tried to use " + attempted + " (" + key + ") and was kicked.");
        if (c.getBoolean("notify", true)) {
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (!staff.getUniqueId().equals(player.getUniqueId()) && staff.hasPermission("revon.protection.notify")) {
                    plugin.send(staff, key + "-notify", "{player}", player.getName(), "{command}", attempted);
                }
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!plugin.antiOp().isOwner(sender)) {
            plugin.send(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            plugin.send(sender, key + "-usage");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("on")) {
            setEnabled(sender, true);
        } else if (sub.equals("off")) {
            setEnabled(sender, false);
        } else if (sub.equals("status")) {
            plugin.send(sender, key + "-status", "{state}",
                    enabled ? "&a" + Text.smallCaps("on") : "&c" + Text.smallCaps("off"));
        } else if (sub.equals("whitelist")) {
            handleWhitelist(sender, args);
        } else if (!extra(sender, args)) {
            plugin.send(sender, key + "-usage");
        }
        return true;
    }

    private void setEnabled(CommandSender sender, boolean value) {
        this.enabled = value;
        plugin.cfg(key).set("enabled", value);
        plugin.file(key).save();
        plugin.send(sender, key + (value ? "-on" : "-off"));
    }

    private void handleWhitelist(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.send(sender, key + "-usage");
            return;
        }
        List<String> names = new ArrayList<>(plugin.cfg(key).getStringList("whitelist"));
        String action = args[1].toLowerCase(Locale.ROOT);

        if (action.equals("list")) {
            String joined = names.isEmpty() ? Text.smallCaps("none") : String.join(", ", names);
            plugin.send(sender, key + "-wl-list", "{names}", joined);
            return;
        }
        if (args.length < 3) {
            plugin.send(sender, key + "-usage");
            return;
        }
        String id = args[2];
        if (!ID.matcher(id).matches()) {
            plugin.send(sender, key + "-wl-invalid");
            return;
        }
        String lower = id.toLowerCase(Locale.ROOT);

        if (action.equals("add")) {
            if (whitelist.contains(lower)) {
                plugin.send(sender, key + "-wl-exists", "{name}", id);
                return;
            }
            names.add(id);
            whitelist.add(lower);
            saveWhitelist(names);
            plugin.send(sender, key + "-wl-added", "{name}", id);
        } else if (action.equals("remove")) {
            if (!whitelist.contains(lower)) {
                plugin.send(sender, key + "-wl-missing", "{name}", id);
                return;
            }
            names.removeIf(n -> n.equalsIgnoreCase(id));
            whitelist.remove(lower);
            saveWhitelist(names);
            plugin.send(sender, key + "-wl-removed", "{name}", id);
        } else {
            plugin.send(sender, key + "-usage");
        }
    }

    private void saveWhitelist(List<String> names) {
        plugin.cfg(key).set("whitelist", names);
        plugin.file(key).save();
    }

    /** Extra sub-commands of a subclass. Return false if args[0] is unknown. */
    protected boolean extra(CommandSender sender, String[] args) {
        return false;
    }

    protected List<String> topLevel() {
        return List.of("on", "off", "status", "whitelist");
    }

    protected void extraTab(String[] args, List<String> options) {
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!plugin.antiOp().isOwner(sender) || args.length == 0) {
            return List.of();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(topLevel());
        } else if (args[0].equalsIgnoreCase("whitelist")) {
            if (args.length == 2) {
                options.addAll(List.of("add", "remove", "list"));
            } else if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
                options.addAll(plugin.cfg(key).getStringList("whitelist"));
            }
        } else {
            extraTab(args, options);
        }
        options.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }
}
