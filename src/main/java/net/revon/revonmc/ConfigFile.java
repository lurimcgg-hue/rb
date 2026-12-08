package net.revon.revonmc;

import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * One yml file in the plugin folder (ta.yml, antiop.yml ...). Defaults come from the jar.
 * With {@code migrate} on, settings that a new version introduced are added to the file automatically,
 * so updating never needs a config reset (existing values are never touched).
 */
public final class ConfigFile {

    private final RevonMC plugin;
    private final String name;
    private final File file;
    private final boolean migrate;
    private YamlConfiguration config;

    public ConfigFile(RevonMC plugin, String name, boolean migrate) {
        this.plugin = plugin;
        this.name = name;
        this.migrate = migrate;
        this.file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        reload();
    }

    public void reload() {
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) {
                loaded.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not read defaults of " + name, ex);
        }
        this.config = loaded;
        if (migrate) {
            addMissingSettings();
        }
    }

    private void addMissingSettings() {
        Configuration defaults = config.getDefaults();
        if (defaults == null) {
            return;
        }
        boolean changed = false;
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key) || config.isSet(key)) {
                continue;
            }
            config.set(key, defaults.get(key));
            changed = true;
        }
        if (changed) {
            save();
            plugin.getLogger().info("Added new settings to " + name);
        }
    }

    public FileConfiguration get() {
        return config;
    }

    public void save() {
        try {
            config.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + name, ex);
        }
    }
}
