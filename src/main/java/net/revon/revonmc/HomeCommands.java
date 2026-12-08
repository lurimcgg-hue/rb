package net.revon.revonmc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.regex.Pattern;

/** /sethome [name], /home [name], /delhome <name>, /homes */
public final class HomeCommands implements CommandExecutor, TabCompleter {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,16}");
    private static final String DEFAULT_NAME = "home";

    private final RevonMC plugin;
    private final File file;
    private final YamlConfiguration homes;

    public HomeCommands(RevonMC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "homes-data.yml");
        this.homes = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            homes.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save homes-data.yml", ex);
        }
    }

    private String base(Player player, String name) {
        return "homes." + player.getUniqueId() + "." + name;
    }

    private List<String> names(Player player) {
        ConfigurationSection section = homes.getConfigurationSection("homes." + player.getUniqueId());
        if (section == null) {
            return new ArrayList<>();
        }
        List<String> list = new ArrayList<>(section.getKeys(false));
        Collections.sort(list);
        return list;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.send(sender, "players-only");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "sethome" -> setHome(player, args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : DEFAULT_NAME);
            case "home" -> goHome(player, args);
            case "delhome" -> delHome(player, args);
            case "homes" -> listHomes(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void setHome(Player player, String name) {
        if (!NAME.matcher(name).matches()) {
            plugin.send(player, "home-invalid-name");
            return;
        }
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null || !SpawnCommands.isSafe(loc)) {
            plugin.send(player, "home-unsafe");
            return;
        }
        String base = base(player, name);
        boolean exists = homes.isConfigurationSection(base);
        if (!exists && !player.hasPermission("revon.homes.unlimited")) {
            int max = Math.max(1, plugin.getConfig().getInt("homes.max", 3));
            if (names(player).size() >= max) {
                plugin.send(player, "home-limit", "{max}", String.valueOf(max));
                return;
            }
        }
        homes.set(base + ".world", world.getName());
        homes.set(base + ".x", loc.getX());
        homes.set(base + ".y", loc.getY());
        homes.set(base + ".z", loc.getZ());
        homes.set(base + ".yaw", (double) loc.getYaw());
        homes.set(base + ".pitch", (double) loc.getPitch());
        save();
        plugin.send(player, "home-set", "{name}", name);
    }

    private void goHome(Player player, String[] args) {
        String name;
        if (args.length > 0) {
            name = args[0].toLowerCase(Locale.ROOT);
        } else {
            List<String> all = names(player);
            if (all.isEmpty()) {
                plugin.send(player, "home-none");
                return;
            }
            if (all.contains(DEFAULT_NAME)) {
                name = DEFAULT_NAME;
            } else if (all.size() == 1) {
                name = all.get(0);
            } else {
                plugin.send(player, "home-list", "{homes}", String.join(", ", all));
                return;
            }
        }
        if (!NAME.matcher(name).matches() || !homes.isConfigurationSection(base(player, name))) {
            plugin.send(player, "home-missing", "{name}", name);
            return;
        }
        String base = base(player, name);
        World world = Bukkit.getWorld(homes.getString(base + ".world", ""));
        if (world == null) {
            plugin.send(player, "home-unsafe");
            return;
        }
        Location loc = new Location(
                world,
                homes.getDouble(base + ".x"),
                homes.getDouble(base + ".y"),
                homes.getDouble(base + ".z"),
                (float) homes.getDouble(base + ".yaw"),
                (float) homes.getDouble(base + ".pitch"));
        if (!SpawnCommands.isSafe(loc)) {
            plugin.send(player, "home-unsafe");
            return;
        }
        final String homeName = name;
        player.teleportAsync(loc, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(success -> {
            if (Boolean.TRUE.equals(success)) {
                plugin.send(player, "home-teleport", "{name}", homeName);
            }
        });
    }

    private void delHome(Player player, String[] args) {
        if (args.length == 0) {
            plugin.send(player, "home-usage-del");
            return;
        }
        String name = args[0].toLowerCase(Locale.ROOT);
        if (!NAME.matcher(name).matches() || !homes.isConfigurationSection(base(player, name))) {
            plugin.send(player, "home-missing", "{name}", name);
            return;
        }
        homes.set(base(player, name), null);
        save();
        plugin.send(player, "home-deleted", "{name}", name);
    }

    private void listHomes(Player player) {
        List<String> all = names(player);
        if (all.isEmpty()) {
            plugin.send(player, "home-none");
            return;
        }
        plugin.send(player, "home-list", "{homes}", String.join(", ", all));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!name.equals("home") && !name.equals("delhome")) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return names(player).stream().filter(s -> s.startsWith(typed)).toList();
    }
}
