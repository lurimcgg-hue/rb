package net.revon.revonmc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/** /discord and /dis - everything is editable in discord.yml */
public final class DiscordCommand implements CommandExecutor, TabCompleter {

    private final RevonMC plugin;

    public DiscordCommand(RevonMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        FileConfiguration cfg = plugin.cfg("discord");
        String link = cfg.getString("link", "");
        String text = cfg.getString("message", "").replace("{link}", link);
        Component message = Text.color(text);
        if (link.startsWith("http://") || link.startsWith("https://")) {
            message = message.clickEvent(ClickEvent.openUrl(link));
        }
        String hover = cfg.getString("hover", "");
        if (!hover.isEmpty()) {
            message = message.hoverEvent(HoverEvent.showText(Text.color(hover.replace("{link}", link))));
        }
        sender.sendMessage(message);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
