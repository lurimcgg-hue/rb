package net.revon.revonmc;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AntiSpamListener implements Listener {

    private final RevonMC plugin;
    private final Map<UUID, Long> lastSent = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastMessage = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> repeats = new ConcurrentHashMap<>();

    private volatile long cooldownMillis = 3000L;
    private volatile int maxRepeat = 3;

    public AntiSpamListener(RevonMC plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration cfg = plugin.cfg("antispam");
        this.cooldownMillis = Math.max(0L, cfg.getLong("cooldown-seconds", 3L)) * 1000L;
        this.maxRepeat = Math.max(1, cfg.getInt("max-same-messages", 3));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.data().isAntiSpamEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("revon.antispam.bypass")) {
            return;
        }

        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();

        Long last = lastSent.get(id);
        if (last != null && now - last < cooldownMillis) {
            long remaining = (long) Math.ceil((cooldownMillis - (now - last)) / 1000.0);
            event.setCancelled(true);
            plugin.send(player, "spam-cooldown", "{seconds}", String.valueOf(Math.max(1L, remaining)));
            return;
        }

        String text = PlainTextComponentSerializer.plainText()
                .serialize(event.message()).trim().toLowerCase(Locale.ROOT);
        String previous = lastMessage.get(id);
        int count = (previous != null && previous.equals(text)) ? repeats.getOrDefault(id, 0) + 1 : 1;

        if (count > maxRepeat) {
            event.setCancelled(true);
            plugin.send(player, "spam-repeat", "{max}", String.valueOf(maxRepeat));
            return;
        }

        lastSent.put(id, now);
        lastMessage.put(id, text);
        repeats.put(id, count);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastSent.remove(id);
        lastMessage.remove(id);
        repeats.remove(id);
    }
}
