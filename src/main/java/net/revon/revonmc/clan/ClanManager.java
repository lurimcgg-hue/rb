package net.revon.revonmc.clan;

import net.revon.revonmc.RevonMC;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;

/** Clans data (clans-data.yml), invitations and clan chat state. */
public final class ClanManager {

    private record Invite(String inviter, long expires) {
    }

    private final RevonMC plugin;
    private final File file;
    private final Map<String, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, Clan> byPlayer = new HashMap<>();
    private final Map<UUID, Map<String, Invite>> invites = new HashMap<>();
    private final Set<UUID> chatMode = new HashSet<>();

    private int minName;
    private int maxName;
    private int minTag;
    private int maxTag;
    private int maxMembers;
    private int inviteSeconds;
    private boolean defaultFriendlyFire;
    private final List<String> blocked = new ArrayList<>();

    public ClanManager(RevonMC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "clans-data.yml");
        reload();
        load();
    }

    // ------------------------------------------------------------------ settings / storage

    public void reload() {
        FileConfiguration c = plugin.cfg("clan");
        minName = Math.max(1, c.getInt("name.min-length", 3));
        maxName = Math.max(minName, c.getInt("name.max-length", 16));
        minTag = Math.max(1, c.getInt("tag.min-length", 2));
        maxTag = Math.max(minTag, c.getInt("tag.max-length", 5));
        maxMembers = Math.max(1, c.getInt("max-members", 20));
        inviteSeconds = Math.max(5, c.getInt("invite-expire-seconds", 60));
        defaultFriendlyFire = c.getBoolean("friendly-fire-default", false);
        blocked.clear();
        for (String word : c.getStringList("blocked-words")) {
            blocked.add(word.toLowerCase(Locale.ROOT));
        }
    }

    private void load() {
        clans.clear();
        byPlayer.clear();
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = data.getConfigurationSection("clans");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(key);
            if (s == null) {
                continue;
            }
            try {
                UUID owner = UUID.fromString(s.getString("owner", ""));
                ConfigurationSection members = s.getConfigurationSection("members");
                String ownerName = members != null && members.getConfigurationSection(owner.toString()) != null
                        ? members.getConfigurationSection(owner.toString()).getString("name", "?") : "?";
                Clan clan = new Clan(s.getString("name", key), s.getString("tag", key), owner, ownerName,
                        s.getLong("created", System.currentTimeMillis()), s.getBoolean("friendly-fire", false));
                if (members != null) {
                    for (String memberKey : members.getKeys(false)) {
                        ConfigurationSection m = members.getConfigurationSection(memberKey);
                        if (m == null) {
                            continue;
                        }
                        UUID id = UUID.fromString(memberKey);
                        if (!clan.isMember(id)) {
                            clan.addMember(id, m.getString("name", "?"));
                        }
                        clan.updateName(id, m.getString("name", "?"));
                        if (!id.equals(owner)) {
                            clan.setRole(id, ClanRole.parse(m.getString("role")));
                        }
                    }
                }
                register(clan);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipped broken clan entry '" + key + "' in clans-data.yml");
            }
        }
    }

    public void save() {
        YamlConfiguration data = new YamlConfiguration();
        for (Clan clan : clans.values()) {
            String path = "clans." + clan.id();
            data.set(path + ".name", clan.name());
            data.set(path + ".tag", clan.tag());
            data.set(path + ".owner", clan.owner().toString());
            data.set(path + ".created", clan.created());
            data.set(path + ".friendly-fire", clan.friendlyFire());
            for (Map.Entry<UUID, ClanRole> entry : clan.roles().entrySet()) {
                String mp = path + ".members." + entry.getKey();
                data.set(mp + ".role", entry.getValue().name());
                data.set(mp + ".name", clan.memberName(entry.getKey()));
            }
        }
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Could not create the plugin data folder.");
            }
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save clans-data.yml", ex);
        }
    }

    private void register(Clan clan) {
        clans.put(clan.id(), clan);
        for (UUID id : clan.roles().keySet()) {
            byPlayer.put(id, clan);
        }
    }

    // ------------------------------------------------------------------ lookups

    public Clan clanOf(UUID id) {
        return byPlayer.get(id);
    }

    public Clan byName(String name) {
        return name == null ? null : clans.get(Clan.key(name));
    }

    public Clan byTag(String tag) {
        for (Clan clan : clans.values()) {
            if (clan.tag().equalsIgnoreCase(tag)) {
                return clan;
            }
        }
        return null;
    }

    public Collection<Clan> all() {
        return clans.values();
    }

    public int maxMembers() {
        return maxMembers;
    }

    public int inviteSeconds() {
        return inviteSeconds;
    }

    public int onlineCount(Clan clan) {
        int count = 0;
        for (UUID id : clan.roles().keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ validation

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final Pattern TAG = Pattern.compile("[A-Za-z0-9]+");

    /** Returns the message key of the problem, or null if the name is fine. */
    public String checkName(String name, Clan ignore) {
        if (name.length() < minName || name.length() > maxName || !NAME.matcher(name).matches()) {
            return "clan-name-invalid";
        }
        if (isBlocked(name)) {
            return "clan-blocked-word";
        }
        Clan existing = byName(name);
        if (existing != null && existing != ignore) {
            return "clan-name-taken";
        }
        return null;
    }

    public String checkTag(String tag, Clan ignore) {
        if (tag.length() < minTag || tag.length() > maxTag || !TAG.matcher(tag).matches()) {
            return "clan-tag-invalid";
        }
        if (isBlocked(tag)) {
            return "clan-blocked-word";
        }
        Clan existing = byTag(tag);
        if (existing != null && existing != ignore) {
            return "clan-tag-taken";
        }
        return null;
    }

    private boolean isBlocked(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String word : blocked) {
            if (!word.isEmpty() && lower.contains(word)) {
                return true;
            }
        }
        return false;
    }

    public int nameMin() {
        return minName;
    }

    public int nameMax() {
        return maxName;
    }

    public int tagMin() {
        return minTag;
    }

    public int tagMax() {
        return maxTag;
    }

    // ------------------------------------------------------------------ operations

    public Clan create(Player leader, String name, String tag) {
        Clan clan = new Clan(name, tag, leader.getUniqueId(), leader.getName(), System.currentTimeMillis(),
                defaultFriendlyFire);
        register(clan);
        save();
        return clan;
    }

    public void disband(Clan clan) {
        for (UUID id : new ArrayList<>(clan.roles().keySet())) {
            byPlayer.remove(id);
            chatMode.remove(id);
        }
        clans.remove(clan.id());
        for (Map<String, Invite> map : invites.values()) {
            map.remove(clan.id());
        }
        save();
    }

    public void rename(Clan clan, String newName) {
        clans.remove(clan.id());
        clan.setName(newName);
        clans.put(clan.id(), clan);
        for (Map<String, Invite> map : invites.values()) {
            map.clear();
        }
        save();
    }

    public void join(Clan clan, Player player) {
        clan.addMember(player.getUniqueId(), player.getName());
        byPlayer.put(player.getUniqueId(), clan);
        Map<String, Invite> mine = invites.get(player.getUniqueId());
        if (mine != null) {
            mine.clear();
        }
        save();
    }

    public void remove(Clan clan, UUID member) {
        clan.removeMember(member);
        byPlayer.remove(member);
        chatMode.remove(member);
        save();
    }

    // ------------------------------------------------------------------ invites

    public void invite(Clan clan, Player target, String inviter) {
        invites.computeIfAbsent(target.getUniqueId(), k -> new HashMap<>())
                .put(clan.id(), new Invite(inviter, System.currentTimeMillis() + inviteSeconds * 1000L));
    }

    public boolean hasInvite(Player player, Clan clan) {
        Map<String, Invite> map = invites.get(player.getUniqueId());
        if (map == null) {
            return false;
        }
        Invite invite = map.get(clan.id());
        if (invite == null) {
            return false;
        }
        if (invite.expires() < System.currentTimeMillis()) {
            map.remove(clan.id());
            return false;
        }
        return true;
    }

    /** Clans that currently have a valid invitation for the player. */
    public List<Clan> pendingInvites(Player player) {
        List<Clan> result = new ArrayList<>();
        Map<String, Invite> map = invites.get(player.getUniqueId());
        if (map == null) {
            return result;
        }
        long now = System.currentTimeMillis();
        map.values().removeIf(invite -> invite.expires() < now);
        for (String id : map.keySet()) {
            Clan clan = clans.get(id);
            if (clan != null) {
                result.add(clan);
            }
        }
        return result;
    }

    public void clearInvites(Player player) {
        invites.remove(player.getUniqueId());
    }

    // ------------------------------------------------------------------ chat mode

    public boolean toggleChat(UUID id) {
        if (chatMode.remove(id)) {
            return false;
        }
        chatMode.add(id);
        return true;
    }

    public boolean inChatMode(UUID id) {
        return chatMode.contains(id);
    }

    public void forget(UUID id) {
        chatMode.remove(id);
        invites.remove(id);
    }
}
