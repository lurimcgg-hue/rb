package net.revon.revonmc;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** A command defined in custom-commands.yml. */
public final class CustomCommand extends Command {

    private static final Pattern DEFAULT_ARG = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

    private final RevonMC plugin;
    private final String usageText;
    private final int minArgs;
    private final int maxArgs;
    private final boolean strict;
    private final boolean allowConsole;
    private final long cooldownMillis;
    private final Pattern argPattern;
    private final List<String> actions;
    private final Map<Integer, List<String>> tab;
    private final Map<UUID, Long> lastUse = new HashMap<>();

    private CustomCommand(RevonMC plugin, String name, String description, String usage, List<String> aliases,
                          int minArgs, int maxArgs, boolean strict, boolean allowConsole, long cooldownMillis,
                          Pattern argPattern, List<String> actions, Map<Integer, List<String>> tab) {
        super(name, description, usage, aliases);
        this.plugin = plugin;
        this.usageText = usage;
        this.minArgs = minArgs;
        this.maxArgs = maxArgs;
        this.strict = strict;
        this.allowConsole = allowConsole;
        this.cooldownMillis = cooldownMillis;
        this.argPattern = argPattern;
        this.actions = actions;
        this.tab = tab;
    }

    static CustomCommand create(RevonMC plugin, String label, ConfigurationSection s) {
        List<String> actions = new ArrayList<>(s.getStringList("actions"));
        String single = s.getString("command", "");
        if (actions.isEmpty() && single != null && !single.isBlank()) {
            actions.add("console: " + single.trim()); // shorthand: one hidden console command
        }
        if (actions.isEmpty()) {
            plugin.getLogger().warning("Custom command '" + label + "' has no actions and was skipped.");
            return null;
        }

        Map<Integer, List<String>> tab = new HashMap<>();
        int highest = 0;
        ConfigurationSection tabSection = s.getConfigurationSection("tab");
        if (tabSection != null) {
            for (String key : tabSection.getKeys(false)) {
                try {
                    int index = Integer.parseInt(key.trim());
                    if (index >= 1) {
                        tab.put(index, tabSection.getStringList(key));
                        highest = Math.max(highest, index);
                    }
                } catch (NumberFormatException ignored) {
                    plugin.getLogger().warning("Custom command '" + label + "': tab key '" + key + "' is not a number.");
                }
            }
        }

        int min = Math.max(0, s.getInt("min-args", 0));
        int max = Math.max(min, s.getInt("max-args", Math.max(min, highest)));

        Pattern pattern = DEFAULT_ARG;
        String regex = s.getString("arg-regex", "");
        if (regex != null && !regex.isBlank()) {
            try {
                pattern = Pattern.compile(regex);
            } catch (PatternSyntaxException ex) {
                plugin.getLogger().warning("Custom command '" + label + "': invalid arg-regex, using the default.");
            }
        }

        List<String> aliases = new ArrayList<>();
        for (String alias : s.getStringList("aliases")) {
            String lower = alias.trim().toLowerCase(Locale.ROOT);
            if (!lower.isEmpty()) {
                aliases.add(lower);
            }
        }

        String usage = s.getString("usage", "/" + label);
        CustomCommand command = new CustomCommand(
                plugin, label, s.getString("description", "Custom command"), usage, aliases,
                min, max, s.getBoolean("strict", false), s.getBoolean("allow-console", true),
                Math.max(0L, s.getLong("cooldown", 0L)) * 1000L, pattern, new ArrayList<>(actions), tab);

        String permission = s.getString("permission", "revon.cmd." + label);
        if (permission != null && !permission.isBlank()) {
            command.setPermission(permission.trim());
        }
        return command;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        String permission = getPermission();
        if (permission != null && !sender.hasPermission(permission)) {
            plugin.send(sender, "no-permission");
            return true;
        }
        if (!allowConsole && !(sender instanceof Player)) {
            plugin.send(sender, "players-only");
            return true;
        }
        if (args.length < minArgs || args.length > maxArgs) {
            plugin.send(sender, "cc-usage", "{usage}", usageText);
            return true;
        }

        String[] values = new String[args.length];
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!argPattern.matcher(arg).matches()) {
                plugin.send(sender, "cc-invalid-arg");
                return true;
            }
            values[i] = arg;
            List<String> options = tab.get(i + 1);
            if (strict && options != null) {
                String match = null;
                for (String option : options) {
                    if (option.equalsIgnoreCase(arg)) {
                        match = option;
                        break;
                    }
                }
                if (match == null && options.contains("@players")) {
                    Player online = Bukkit.getPlayerExact(arg);
                    if (online != null) {
                        match = online.getName();
                    }
                }
                if (match == null) {
                    plugin.send(sender, "cc-invalid-arg");
                    return true;
                }
                values[i] = match;
            }
        }

        if (cooldownMillis > 0 && sender instanceof Player player && !player.hasPermission("revon.cmd.bypass")) {
            long now = System.currentTimeMillis();
            Long last = lastUse.get(player.getUniqueId());
            if (last != null && now - last < cooldownMillis) {
                long left = (long) Math.ceil((cooldownMillis - (now - last)) / 1000.0);
                plugin.send(sender, "cc-cooldown", "{seconds}", String.valueOf(Math.max(1L, left)));
                return true;
            }
            if (lastUse.size() > 500) {
                lastUse.clear();
            }
            lastUse.put(player.getUniqueId(), now);
        }

        for (String action : actions) {
            run(sender, action, values);
        }
        return true;
    }

    private void run(CommandSender sender, String action, String[] values) {
        int colon = action.indexOf(':');
        if (colon < 1) {
            return;
        }
        String type = action.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String body = fill(action.substring(colon + 1).trim(), sender, values);
        try {
            switch (type) {
                case "console" -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), stripSlash(body));
                case "player" -> {
                    if (sender instanceof Player player) {
                        player.performCommand(stripSlash(body));
                    }
                }
                case "message" -> sender.sendMessage(Text.color(body));
                case "broadcast" -> Bukkit.broadcast(Text.color(body));
                default -> plugin.getLogger().warning("Unknown action type '" + type + "' in /" + getName());
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Action failed in /" + getName() + ": " + ex.getMessage());
        }
    }

    private static String stripSlash(String text) {
        return text.startsWith("/") ? text.substring(1) : text;
    }

    private static String fill(String text, CommandSender sender, String[] values) {
        String out = text.replace("{player}", sender.getName()).replace("{args}", String.join(" ", values));
        for (int i = 1; i <= 9; i++) {
            out = out.replace("{arg" + i + "}", i <= values.length ? values[i - 1] : "");
        }
        return out;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        String permission = getPermission();
        if (permission != null && !sender.hasPermission(permission)) {
            return List.of();
        }
        List<String> options = tab.get(args.length);
        if (options == null) {
            return List.of();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.equals("@players")) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getName().toLowerCase(Locale.ROOT).startsWith(typed)) {
                        out.add(player.getName());
                    }
                }
            } else if (option.toLowerCase(Locale.ROOT).startsWith(typed)) {
                out.add(option);
            }
        }
        return out;
    }
}
