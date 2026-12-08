package net.revon.revonmc;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AntiCmd: anyone who is not whitelisted and types a protected command is kicked. Commands live in anticmd.yml. */
public final class AntiCmdManager extends ProtectionBase {

    private static final Pattern RUN = Pattern.compile("\\brun\\s+/?(\\S+)");

    private final Set<String> commands = new HashSet<>();

    public AntiCmdManager(RevonMC plugin) {
        super(plugin, "anticmd");
        reload();
    }

    /** "//cut" -> "/cut", "/kill" -> "kill" (the label as it appears after the first slash). */
    private static String norm(String input) {
        String text = input.trim().toLowerCase(Locale.ROOT);
        if (text.startsWith("/")) {
            text = text.substring(1);
        }
        return text;
    }

    /** The command label of a typed line, without the leading slash and without a "plugin:" prefix. */
    private static String labelOf(String lowerMessage) {
        int end = lowerMessage.indexOf(' ');
        String label = end == -1 ? lowerMessage.substring(1) : lowerMessage.substring(1, end);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        return label;
    }

    @Override
    protected void onReload(FileConfiguration c) {
        commands.clear();
        for (String raw : c.getStringList("commands")) {
            String normalized = norm(raw);
            if (!normalized.isEmpty()) {
                commands.add(normalized);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!enabled || commands.isEmpty()) {
            return;
        }
        String message = event.getMessage();
        if (message.length() < 2) {
            return;
        }
        String lower = message.trim().toLowerCase(Locale.ROOT);
        if (lower.length() < 2) {
            return;
        }
        String label = labelOf(lower);
        if (!commands.contains(label)) {
            // /execute ... run <protected command> must not be a way around the list
            label = null;
            if (lower.contains(" run ")) {
                Matcher matcher = RUN.matcher(lower);
                while (matcher.find()) {
                    String inner = labelOf("/" + matcher.group(1));
                    if (commands.contains(inner)) {
                        label = inner;
                        break;
                    }
                }
            }
            if (label == null) {
                return;
            }
        }
        Player player = event.getPlayer();
        if (isWhitelisted(player)) {
            return;
        }
        event.setCancelled(true);
        String shown = "/" + label;
        String reason = plugin.cfg(key).getString("reason", "AntiCmd: {command}").replace("{command}", shown);
        punish(player, reason, shown);
    }

    @Override
    protected boolean extra(CommandSender sender, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        List<String> list = new ArrayList<>(plugin.cfg(key).getStringList("commands"));

        if (sub.equals("list")) {
            String joined = list.isEmpty() ? Text.smallCaps("none") : String.join(", ", list);
            plugin.send(sender, "anticmd-cmd-list", "{commands}", joined);
            return true;
        }
        if (!sub.equals("add") && !sub.equals("remove")) {
            return false;
        }
        if (args.length < 2) {
            return false;
        }
        String normalized = norm(args[1]);
        if (normalized.isEmpty()) {
            plugin.send(sender, "anticmd-cmd-invalid");
            return true;
        }
        String stored = (args[1].startsWith("/") ? args[1] : "/" + args[1]).toLowerCase(Locale.ROOT);

        if (sub.equals("add")) {
            if (commands.contains(normalized)) {
                plugin.send(sender, "anticmd-cmd-exists", "{command}", stored);
                return true;
            }
            list.add(stored);
            commands.add(normalized);
        } else {
            if (!commands.contains(normalized)) {
                plugin.send(sender, "anticmd-cmd-missing", "{command}", stored);
                return true;
            }
            list.removeIf(entry -> norm(entry).equals(normalized));
            commands.remove(normalized);
        }
        plugin.cfg(key).set("commands", list);
        plugin.file(key).save();
        plugin.send(sender, sub.equals("add") ? "anticmd-cmd-added" : "anticmd-cmd-removed", "{command}", stored);
        return true;
    }

    @Override
    protected List<String> topLevel() {
        return List.of("on", "off", "status", "whitelist", "add", "remove", "list");
    }

    @Override
    protected void extraTab(String[] args, List<String> options) {
        if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
            options.addAll(plugin.cfg(key).getStringList("commands"));
        }
    }
}
