package net.revon.revonmc.clan;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.revon.revonmc.RevonMC;
import net.revon.revonmc.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/** Friendly fire, clan chat mode and keeping member names up to date. */
public final class ClanListener implements Listener {

    private final RevonMC plugin;
    private final ClanManager manager;

    public ClanListener(RevonMC plugin, ClanManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        Clan clan = manager.clanOf(attacker.getUniqueId());
        if (clan == null || clan.friendlyFire() || !clan.isMember(victim.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        attacker.sendActionBar(plugin.msg("clan-ff-block"));
    }

    private static Player attackerOf(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!manager.inChatMode(player.getUniqueId())) {
            return;
        }
        Clan clan = manager.clanOf(player.getUniqueId());
        if (clan == null) {
            manager.forget(player.getUniqueId());
            return;
        }
        event.setCancelled(true);
        sendClanChat(player, clan, PlainTextComponentSerializer.plainText().serialize(event.message()));
    }

    /** Sends a clan chat message to every online member (and to staff with revon.clan.spy). */
    public void sendClanChat(Player from, Clan clan, String message) {
        FileConfiguration c = plugin.cfg("clan");
        String format = plugin.raw("clan-chat-format", "{player}", from.getName(), "{clan}", clan.name(),
                "{tag}", clan.tag(), "{role}", c.getString("roles." + clan.role(from.getUniqueId()).name().toLowerCase(), ""));
        TextColor color = Text.parseColor(c.getString("chat-message-color", "white"), NamedTextColor.WHITE);
        String[] parts = format.split("\\{message}", 2);
        Component line = Text.color(parts[0]).append(Component.text(message, color));
        if (parts.length > 1) {
            line = line.append(Text.color(parts[1]));
        }
        for (UUID id : clan.roles().keySet()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                member.sendMessage(line);
            }
        }
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!clan.isMember(staff.getUniqueId()) && staff.hasPermission("revon.clan.spy")) {
                staff.sendMessage(line);
            }
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Clan clan = manager.clanOf(player.getUniqueId());
        if (clan != null && !clan.memberName(player.getUniqueId()).equals(player.getName())) {
            clan.updateName(player.getUniqueId(), player.getName());
            manager.save();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.forget(event.getPlayer().getUniqueId());
    }
}
