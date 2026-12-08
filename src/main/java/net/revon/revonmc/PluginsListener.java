package net.revon.revonmc;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.Locale;
import java.util.Set;

/**
 * - Players without "revon.plugins" (non-OP) get the no-permission message on /pl and /plugins.
 * - Players with the permission see the list, unless /offpl was used (then the reply is cancelled silently).
 */
public final class PluginsListener implements Listener {

    private static final String PERMISSION = "revon.plugins";
    private static final Set<String> TARGETS = Set.of("pl", "plugins", "bukkit:pl", "bukkit:plugins");

    private final RevonMC plugin;

    public PluginsListener(RevonMC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        if (message.length() < 2) {
            return;
        }
        String label = message.substring(1).trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (!TARGETS.contains(label)) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.hasPermission(PERMISSION)) {
            event.setCancelled(true);
            plugin.send(player, "no-permission");
            return;
        }
        if (plugin.data().isPluginsHidden()) {
            event.setCancelled(true); // silent: no reply at all
        }
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (event.getPlayer().hasPermission(PERMISSION)) {
            return;
        }
        event.getCommands().removeIf(name -> TARGETS.contains(name.toLowerCase(Locale.ROOT)));
    }
}
