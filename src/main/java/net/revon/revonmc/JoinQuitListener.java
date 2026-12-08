package net.revon.revonmc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;

/** Join / quit / kill messages, all editable in joinquit.yml. */
public final class JoinQuitListener implements Listener {

    private final RevonMC plugin;
    private final VanishManager vanish;

    public JoinQuitListener(RevonMC plugin, VanishManager vanish) {
        this.plugin = plugin;
        this.vanish = vanish;
    }

    private static Component build(String format, Player player) {
        if (format == null || format.isEmpty()) {
            return null; // hides the message
        }
        String name = player.getName();
        return Text.color(format.replace("%name%", name).replace("{name}", name));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        FileConfiguration c = plugin.cfg("joinquit");
        if (!c.getBoolean("enabled", true)) {
            return;
        }
        event.joinMessage(build(c.getString("join", ""), event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        FileConfiguration c = plugin.cfg("joinquit");
        if (!c.getBoolean("enabled", true)) {
            return;
        }
        Player player = event.getPlayer();
        if (c.getBoolean("hide-vanished", true) && vanish.isVanished(player.getUniqueId())) {
            event.quitMessage(null);
            return;
        }
        event.quitMessage(build(c.getString("quit", ""), player));
    }

    /** %1% = victim, %2% = killer, %3% = weapon. Only used when a player is killed by another player. */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        FileConfiguration c = plugin.cfg("joinquit");
        String format = c.getString("kill", "");
        if (!c.getBoolean("kill-enabled", true) || format.isEmpty()) {
            return;
        }
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        String text = format
                .replace("%1%", clean(victim.getName()))
                .replace("%2%", clean(killer.getName()))
                .replace("%3%", weapon(killer, c));
        event.deathMessage(Text.color(text));
    }

    private static String weapon(Player killer, FileConfiguration c) {
        ItemStack item = killer.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            return clean(c.getString("kill-no-item", "fist"));
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            Component name = meta.displayName();
            if (name != null) {
                return clean(PlainTextComponentSerializer.plainText().serialize(name));
            }
        }
        return Text.smallCaps(item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    /** Players cannot inject color codes through names. */
    private static String clean(String text) {
        return text.replace("&", "");
    }
}
