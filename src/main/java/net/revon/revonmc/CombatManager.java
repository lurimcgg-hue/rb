package net.revon.revonmc;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Combat tag (converted from the old VitrexMC Skript):
 * tag on player-vs-player damage, countdown + progress bar on the action bar, no entering safe zones,
 * no commands, quitting while tagged = drop everything and die.
 * The repeating task only exists while somebody is tagged, so it costs nothing when idle.
 */
public final class CombatManager implements Listener {

    private static final String BYPASS = "revon.combat.bypass";

    private static final class Tag {
        int remaining;
        String targetName;
        UUID targetId;

        Tag(int remaining, String targetName, UUID targetId) {
            this.remaining = remaining;
            this.targetName = targetName;
            this.targetId = targetId;
        }
    }

    private record Region(String world, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        boolean contains(Location loc) {
            if (loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(world)) {
                return false;
            }
            double x = loc.getX();
            double y = loc.getY();
            double z = loc.getZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    private final RevonMC plugin;
    private final Map<UUID, Tag> tags = new HashMap<>();
    private final Map<UUID, Long> lastWarn = new HashMap<>();
    private BukkitTask task;

    // settings (reload())
    private boolean enabled;
    private int combatTime;
    private String symbol;
    private String onColor;
    private String offColor;
    private boolean blockSafeZone;
    private boolean blockCommands;
    private boolean punishKick;
    private double spawnRadius;
    private double pushSpeed;
    private final Set<String> allowedCommands = new HashSet<>();
    private final List<String> wgNames = new ArrayList<>();
    private final List<Region> regions = new ArrayList<>();
    private boolean wgEnabled;
    private WorldGuardHook wgHook;
    private boolean wgFailed;

    public CombatManager(RevonMC plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration c = plugin.cfg("combat");
        enabled = c.getBoolean("enabled", true);
        combatTime = Math.max(1, c.getInt("combat-time", 15));
        symbol = c.getString("bar.symbol", "▪");
        onColor = c.getString("bar.on-color", "&a");
        offColor = c.getString("bar.off-color", "&8");
        blockSafeZone = c.getBoolean("safe-zones.block-entry", true);
        blockCommands = c.getBoolean("block-commands", true);
        punishKick = c.getBoolean("punish-on-kick", false);
        spawnRadius = c.getDouble("safe-zones.spawn-radius", 0);
        pushSpeed = c.getDouble("safe-zones.push-speed", 0.8);
        allowedCommands.clear();
        for (String cmd : c.getStringList("allowed-commands")) {
            allowedCommands.add(cmd.toLowerCase(Locale.ROOT).replace("/", "").trim());
        }
        wgNames.clear();
        for (String name : c.getStringList("safe-zones.worldguard.region-names")) {
            wgNames.add(name.toLowerCase(Locale.ROOT));
        }
        wgEnabled = c.getBoolean("safe-zones.worldguard.enabled", true) && !wgNames.isEmpty();
        regions.clear();
        ConfigurationSection section = c.getConfigurationSection("safe-zones.regions");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection r = section.getConfigurationSection(key);
                if (r == null || r.getString("world") == null) {
                    continue;
                }
                regions.add(new Region(r.getString("world", ""),
                        Math.min(r.getDouble("x1"), r.getDouble("x2")), Math.min(r.getDouble("y1"), r.getDouble("y2")),
                        Math.min(r.getDouble("z1"), r.getDouble("z2")), Math.max(r.getDouble("x1"), r.getDouble("x2")),
                        Math.max(r.getDouble("y1"), r.getDouble("y2")), Math.max(r.getDouble("z1"), r.getDouble("z2"))));
            }
        }
        if (!enabled) {
            tags.clear();
            stopTask();
        }
    }

    public void shutdown() {
        stopTask();
        tags.clear();
        lastWarn.clear();
    }

    public boolean isTagged(Player player) {
        return tags.containsKey(player.getUniqueId());
    }

    // ------------------------------------------------------------------ tagging

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!enabled || !(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = resolveAttacker(event.getDamager());
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        tag(attacker, victim);
        tag(victim, attacker);
    }

    private static Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    private void tag(Player player, Player target) {
        if (player.hasPermission(BYPASS)) {
            return;
        }
        Tag existing = tags.get(player.getUniqueId());
        if (existing == null) {
            tags.put(player.getUniqueId(), new Tag(combatTime, target.getName(), target.getUniqueId()));
        } else {
            existing.remaining = combatTime;
            existing.targetName = target.getName();
            existing.targetId = target.getUniqueId();
        }
        show(player, tags.get(player.getUniqueId()));
        startTask();
    }

    private void startTask() {
        if (task != null) {
            return;
        }
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tick() {
        Iterator<Map.Entry<UUID, Tag>> it = tags.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Tag> entry = it.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                it.remove();
                continue;
            }
            Tag tag = entry.getValue();
            tag.remaining--;
            if (tag.remaining > 0) {
                show(player, tag);
            } else {
                it.remove();
                player.sendActionBar(plugin.msg("combat-ended-bar"));
            }
        }
        if (tags.isEmpty()) {
            stopTask();
            lastWarn.clear();
        }
    }

    private void show(Player player, Tag tag) {
        StringBuilder bar = new StringBuilder();
        for (int i = 1; i <= combatTime; i++) {
            bar.append(i <= tag.remaining ? onColor : offColor).append(symbol);
        }
        Component line = plugin.msg("combat-bar",
                "{target}", tag.targetName, "{bar}", bar.toString(), "{time}", String.valueOf(tag.remaining));
        if (!plugin.raw("combat-bar").contains("{time}")) {
            // an older combat.yml without {time}: still show the seconds left
            line = line.append(Text.color(" &8&l┃ &e&l" + tag.remaining + "ꜱ"));
        }
        player.sendActionBar(line);
    }

    /** Ends the combat of a player and of everybody whose opponent was that player. */
    private void clear(UUID id, boolean notifyOpponents) {
        tags.remove(id);
        Iterator<Map.Entry<UUID, Tag>> it = tags.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Tag> entry = it.next();
            if (id.equals(entry.getValue().targetId)) {
                it.remove();
                Player other = Bukkit.getPlayer(entry.getKey());
                if (notifyOpponents && other != null) {
                    other.sendActionBar(plugin.msg("combat-ended-bar"));
                }
            }
        }
        lastWarn.remove(id);
        if (tags.isEmpty()) {
            stopTask();
        }
    }

    // ------------------------------------------------------------------ death / respawn / quit

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        boolean wasTagged = tags.containsKey(victim.getUniqueId());
        Player killer = victim.getKiller();
        clear(victim.getUniqueId(), true);
        if (!enabled || killer == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        boolean killerTagged = tags.containsKey(killer.getUniqueId());
        if (!wasTagged && !killerTagged) {
            return;
        }
        tags.remove(killer.getUniqueId());
        if (tags.isEmpty()) {
            stopTask();
        }
        killer.sendActionBar(plugin.msg("combat-ended-bar"));
        showTitle(killer, "combat-kill-title", "combat-kill-subtitle", "{victim}", victim.getName(), 2);
        showTitle(victim, "combat-death-title", "combat-death-subtitle", "{attacker}", killer.getName(), 3);
    }

    private void showTitle(Player player, String titleKey, String subtitleKey, String placeholder, String value, int seconds) {
        Component title = plugin.msg(titleKey);
        Component subtitle = plugin.msg(subtitleKey, placeholder, value);
        player.showTitle(Title.title(title, subtitle,
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(seconds), Duration.ofMillis(500))));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        clear(event.getPlayer().getUniqueId(), false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        boolean tagged = tags.containsKey(id);
        clear(id, true);
        if (!enabled || !tagged || Bukkit.isStopping() || player.hasPermission(BYPASS)) {
            return;
        }
        if (!punishKick && event.getReason() == PlayerQuitEvent.QuitReason.KICKED) {
            return;
        }
        Bukkit.broadcast(plugin.msg("combat-quit", "{player}", player.getName()));
        Location where = player.getLocation();
        if (where.getWorld() != null) {
            for (ItemStack item : player.getInventory().getContents()) {
                if (item != null && !item.getType().isAir()) {
                    where.getWorld().dropItemNaturally(where, item);
                }
            }
        }
        player.getInventory().clear();
        player.setHealth(0.0);
    }

    // ------------------------------------------------------------------ commands

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!enabled || !blockCommands) {
            return;
        }
        Player player = event.getPlayer();
        if (!tags.containsKey(player.getUniqueId()) || player.hasPermission(BYPASS)) {
            return;
        }
        String label = event.getMessage().trim();
        if (label.startsWith("/")) {
            label = label.substring(1);
        }
        int space = label.indexOf(' ');
        if (space >= 0) {
            label = label.substring(0, space);
        }
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        if (allowedCommands.contains(label.toLowerCase(Locale.ROOT))) {
            return;
        }
        event.setCancelled(true);
        plugin.send(player, "combat-command");
    }

    // ------------------------------------------------------------------ safe zones

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (tags.isEmpty() || !blockSafeZone) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ())) {
            return;
        }
        Player player = event.getPlayer();
        if (!tags.containsKey(player.getUniqueId()) || !isSafeZone(to) || isSafeZone(from)) {
            return;
        }
        event.setCancelled(true);
        Vector push = from.toVector().subtract(to.toVector()).setY(0);
        if (push.lengthSquared() > 0) {
            player.setVelocity(push.normalize().multiply(pushSpeed).setY(0.2));
        }
        warn(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (tags.isEmpty() || !blockSafeZone) {
            return;
        }
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (!tags.containsKey(player.getUniqueId()) || to == null || !isSafeZone(to) || isSafeZone(event.getFrom())) {
            return;
        }
        event.setCancelled(true);
        warn(player);
    }

    private void warn(Player player) {
        long now = System.currentTimeMillis();
        Long last = lastWarn.get(player.getUniqueId());
        if (last != null && now - last < 1500L) {
            return;
        }
        lastWarn.put(player.getUniqueId(), now);
        plugin.send(player, "combat-safezone");
    }

    private boolean isSafeZone(Location loc) {
        if (spawnRadius > 0) {
            Location spawn = plugin.data().getSpawn();
            if (spawn != null && spawn.getWorld() != null && spawn.getWorld().equals(loc.getWorld())
                    && spawn.distanceSquared(loc) <= spawnRadius * spawnRadius) {
                return true;
            }
        }
        for (Region region : regions) {
            if (region.contains(loc)) {
                return true;
            }
        }
        return wgEnabled && inWorldGuardRegion(loc);
    }

    // ------------------------------------------------------------------ optional WorldGuard (reflection, no dependency)

    private boolean inWorldGuardRegion(Location loc) {
        if (wgFailed || Bukkit.getPluginManager().getPlugin("WorldGuard") == null) {
            return false;
        }
        try {
            if (wgHook == null) {
                wgHook = new WorldGuardHook();
            }
            for (String id : wgHook.regionIds(loc)) {
                String lower = id.toLowerCase(Locale.ROOT);
                for (String name : wgNames) {
                    if (lower.contains(name)) {
                        return true;
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            wgFailed = true;
            plugin.getLogger().warning("WorldGuard safe zones disabled (" + ex + "). Use safe-zones.regions in combat.yml.");
        }
        return false;
    }

    private static final class WorldGuardHook {
        private final Object query;
        private final Method adapt;
        private final Method applicable;
        private final Method getRegions;
        private final Method getId;

        WorldGuardHook() throws ReflectiveOperationException {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Class<?> platformClass = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform");
            Class<?> containerClass = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer");
            Class<?> queryClass = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery");
            Class<?> setClass = Class.forName("com.sk89q.worldguard.protection.ApplicableRegionSet");
            Class<?> regionClass = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion");
            Class<?> weLocation = Class.forName("com.sk89q.worldedit.util.Location");
            Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");

            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            Object container = platformClass.getMethod("getRegionContainer").invoke(platform);
            this.query = containerClass.getMethod("createQuery").invoke(container);
            this.adapt = adapter.getMethod("adapt", Location.class);
            this.applicable = queryClass.getMethod("getApplicableRegions", weLocation);
            this.getRegions = setClass.getMethod("getRegions");
            this.getId = regionClass.getMethod("getId");
        }

        List<String> regionIds(Location loc) throws ReflectiveOperationException {
            Object weLoc = adapt.invoke(null, loc);
            Object set = applicable.invoke(query, weLoc);
            List<String> ids = new ArrayList<>();
            for (Object region : (Iterable<?>) getRegions.invoke(set)) {
                ids.add(String.valueOf(getId.invoke(region)));
            }
            return ids;
        }
    }
}
