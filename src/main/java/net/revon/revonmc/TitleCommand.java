package net.revon.revonmc;

import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;

public final class TitleCommand implements CommandExecutor, TabCompleter {

    private final RevonMC plugin;

    public TitleCommand(RevonMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("revon.ta")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            plugin.send(sender, "ta-usage");
            return true;
        }

        FileConfiguration cfg = plugin.cfg("ta");
        String message = String.join(" ", args);

        TextColor titleColor = Text.parseColor(cfg.getString("title-color"), NamedTextColor.GOLD);
        TextColor subColor = Text.parseColor(cfg.getString("subtitle-color"), NamedTextColor.WHITE);

        Component top = Text.color(cfg.getString("title", "Revon MC")).colorIfAbsent(titleColor);
        Component bottom = Text.color(message).colorIfAbsent(subColor);

        Title.Times times = Title.Times.times(
                Duration.ofMillis(Math.max(0, cfg.getInt("fade-in", 10)) * 50L),
                Duration.ofMillis(Math.max(0, cfg.getInt("stay", 60)) * 50L),
                Duration.ofMillis(Math.max(0, cfg.getInt("fade-out", 20)) * 50L));
        Title title = Title.title(top, bottom, times);

        Sound sound = null;
        if (cfg.getBoolean("sound.enabled", true)) {
            sound = Text.sound(
                    cfg.getString("sound.name", "entity.experience_orb.pickup"),
                    (float) cfg.getDouble("sound.volume", 0.5),
                    (float) cfg.getDouble("sound.pitch", 1.0));
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showTitle(title);
            if (sound != null) {
                player.playSound(sound);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
