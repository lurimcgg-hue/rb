package net.revon.revonmc;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** fly, heal, feed, gm, clearchat, broadcast, ping, rules, tpall */
public final class UtilityCommands implements CommandExecutor, TabCompleter {

    private static final List<String> MODES =
            List.of("0", "1", "2", "3", "survival", "creative", "adventure", "spectator");

    private final RevonMC plugin;

    public UtilityCommands(RevonMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "fly" -> fly(sender, args);
            case "heal" -> heal(sender, args);
            case "feed" -> feed(sender, args);
            case "gm" -> gm(sender, args);
            case "clearchat" -> clearChat(sender);
            case "broadcast" -> broadcast(sender, args);
            case "ping" -> ping(sender, args);
            case "rules" -> rules(sender);
            case "tpall" -> tpAll(sender);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Resolves the target player: args[index] if given, otherwise the sender. Sends the error and returns null on failure. */
    private Player target(CommandSender sender, String[] args, int index, boolean requireOthers) {
        if (args.length > index) {
            Player found = Bukkit.getPlayerExact(args[index]);
            if (found == null) {
                plugin.send(sender, "player-not-found");
                return null;
            }
            boolean self = sender instanceof Player sp && sp.getUniqueId().equals(found.getUniqueId());
            if (requireOthers && !self && !sender.hasPermission("revon.others")) {
                plugin.send(sender, "no-permission-others");
                return null;
            }
            return found;
        }
        if (sender instanceof Player player) {
            return player;
        }
        plugin.send(sender, "players-only");
        return null;
    }

    private void fly(CommandSender sender, String[] args) {
        Player target = target(sender, args, 0, true);
        if (target == null) {
            return;
        }
        GameMode mode = target.getGameMode();
        if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
            plugin.send(sender, "fly-gamemode");
            return;
        }
        boolean enable = !target.getAllowFlight();
        target.setAllowFlight(enable);
        if (!enable) {
            target.setFlying(false);
        }
        plugin.send(target, enable ? "fly-on" : "fly-off");
        if (!target.getUniqueId().equals(idOf(sender))) {
            plugin.send(sender, enable ? "fly-other-on" : "fly-other-off", "{player}", target.getName());
        }
    }

    @SuppressWarnings("deprecation")
    private void heal(CommandSender sender, String[] args) {
        Player target = target(sender, args, 0, true);
        if (target == null || target.isDead()) {
            return;
        }
        target.setHealth(target.getMaxHealth());
        target.setFireTicks(0);
        plugin.send(target, "healed");
        if (!target.getUniqueId().equals(idOf(sender))) {
            plugin.send(sender, "heal-other", "{player}", target.getName());
        }
    }

    private void feed(CommandSender sender, String[] args) {
        Player target = target(sender, args, 0, true);
        if (target == null) {
            return;
        }
        target.setFoodLevel(20);
        target.setSaturation(20f);
        target.setExhaustion(0f);
        plugin.send(target, "fed");
        if (!target.getUniqueId().equals(idOf(sender))) {
            plugin.send(sender, "feed-other", "{player}", target.getName());
        }
    }

    private void gm(CommandSender sender, String[] args) {
        if (args.length == 0) {
            plugin.send(sender, "gm-usage");
            return;
        }
        GameMode mode = parseMode(args[0]);
        if (mode == null) {
            plugin.send(sender, "gm-invalid");
            return;
        }
        Player target = target(sender, args, 1, true);
        if (target == null) {
            return;
        }
        target.setGameMode(mode);
        String modeName = Text.smallCaps(mode.name().toLowerCase(Locale.ROOT));
        plugin.send(target, "gm-set", "{mode}", modeName);
        if (!target.getUniqueId().equals(idOf(sender))) {
            plugin.send(sender, "gm-set-other", "{player}", target.getName(), "{mode}", modeName);
        }
    }

    private GameMode parseMode(String input) {
        return switch (input.toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
    }

    private void clearChat(CommandSender sender) {
        int lines = Math.max(1, Math.min(300, plugin.getConfig().getInt("clearchat.lines", 100)));
        Component blank = Component.text(" ");
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("revon.clearchat.bypass")) {
                continue;
            }
            for (int i = 0; i < lines; i++) {
                player.sendMessage(blank);
            }
        }
        Bukkit.broadcast(plugin.msg("chat-cleared", "{player}", sender.getName()));
    }

    private void broadcast(CommandSender sender, String[] args) {
        if (args.length == 0) {
            plugin.send(sender, "broadcast-usage");
            return;
        }
        Bukkit.broadcast(plugin.msg("broadcast", "{message}", String.join(" ", args)));
    }

    private void ping(CommandSender sender, String[] args) {
        Player target = target(sender, args, 0, false);
        if (target == null) {
            return;
        }
        int ping = target.getPing();
        String color = ping < 80 ? "&a" : (ping < 150 ? "&e" : "&c");
        String value = color + ping;
        if (target.getUniqueId().equals(idOf(sender))) {
            plugin.send(sender, "ping-self", "{ping}", value);
        } else {
            plugin.send(sender, "ping-other", "{player}", target.getName(), "{ping}", value);
        }
    }

    private void rules(CommandSender sender) {
        plugin.send(sender, "rules-header");
        for (String line : plugin.getConfig().getStringList("rules.lines")) {
            sender.sendMessage(Text.color(line));
        }
    }

    private void tpAll(CommandSender sender) {
        if (!(sender instanceof Player self)) {
            plugin.send(sender, "players-only");
            return;
        }
        int count = 0;
        for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            if (player.getUniqueId().equals(self.getUniqueId())) {
                continue;
            }
            player.teleportAsync(self.getLocation(), PlayerTeleportEvent.TeleportCause.PLUGIN);
            plugin.send(player, "tpall-target", "{player}", self.getName());
            count++;
        }
        if (count == 0) {
            plugin.send(self, "tpall-none");
        } else {
            plugin.send(self, "tpall-done", "{count}", String.valueOf(count));
        }
    }

    private java.util.UUID idOf(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId() : null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        String typed = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        switch (name) {
            case "gm" -> {
                if (args.length == 1) {
                    return MODES.stream().filter(s -> s.startsWith(typed)).toList();
                }
                if (args.length == 2 && sender.hasPermission("revon.others")) {
                    return players(sender, typed);
                }
            }
            case "fly", "heal", "feed" -> {
                if (args.length == 1 && sender.hasPermission("revon.others")) {
                    return players(sender, typed);
                }
            }
            case "ping" -> {
                if (args.length == 1) {
                    return players(sender, typed);
                }
            }
            default -> {
            }
        }
        return List.of();
    }

    private List<String> players(CommandSender sender, String typed) {
        List<String> out = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (sender instanceof Player viewer && !viewer.canSee(player)) {
                continue;
            }
            if (player.getName().toLowerCase(Locale.ROOT).startsWith(typed)) {
                out.add(player.getName());
            }
        }
        return out;
    }
}
