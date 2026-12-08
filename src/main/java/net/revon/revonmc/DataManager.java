package net.revon.revonmc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public final class DataManager {

    private final RevonMC plugin;
    private final File file;
    private YamlConfiguration data;

    private volatile boolean pluginsHidden;
    private volatile boolean antiSpam;

    public DataManager(RevonMC plugin) {
        this.plugin = plugin;
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create the plugin data folder.");
        }
        this.file = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    public void load() {
        this.data = YamlConfiguration.loadConfiguration(file);
        this.pluginsHidden = data.getBoolean("plugins-hidden", false);
        this.antiSpam = data.getBoolean("antispam", plugin.cfg("antispam").getBoolean("default-enabled", true));
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", ex);
        }
    }

    public boolean isPluginsHidden() {
        return pluginsHidden;
    }

    public void setPluginsHidden(boolean value) {
        this.pluginsHidden = value;
        data.set("plugins-hidden", value);
        save();
    }

    public boolean isAntiSpamEnabled() {
        return antiSpam;
    }

    public void setAntiSpamEnabled(boolean value) {
        this.antiSpam = value;
        data.set("antispam", value);
        save();
    }

    public void setSpawn(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        data.set("spawn.world", world.getName());
        data.set("spawn.x", loc.getX());
        data.set("spawn.y", loc.getY());
        data.set("spawn.z", loc.getZ());
        data.set("spawn.yaw", (double) loc.getYaw());
        data.set("spawn.pitch", (double) loc.getPitch());
        save();
    }

    /** Returns the saved spawn, or null if it is not set or its world is not loaded. */
    public Location getSpawn() {
        if (!data.isConfigurationSection("spawn")) {
            return null;
        }
        String worldName = data.getString("spawn.world");
        if (worldName == null) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                data.getDouble("spawn.x"),
                data.getDouble("spawn.y"),
                data.getDouble("spawn.z"),
                (float) data.getDouble("spawn.yaw"),
                (float) data.getDouble("spawn.pitch"));
    }
}
