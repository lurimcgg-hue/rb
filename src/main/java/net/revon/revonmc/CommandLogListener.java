package net.revon.revonmc;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** Every command typed by someone with revon.v.cmd is sent to Discord as "name: /command". */
public final class CommandLogListener implements Listener {

    private final RevonMC plugin;

    public CommandLogListener(RevonMC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("revon.v.cmd")) {
            plugin.webhook().logCommand(player.getName(), event.getMessage());
        }
    }
}
