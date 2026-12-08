package net.revon.revonmc.clan;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** One clan. Members keep their last known name so offline members can be listed and managed. */
public final class Clan {

    private String name;
    private String tag;
    private UUID owner;
    private final long created;
    private boolean friendlyFire;
    private final Map<UUID, ClanRole> roles = new LinkedHashMap<>();
    private final Map<UUID, String> names = new LinkedHashMap<>();

    public Clan(String name, String tag, UUID owner, String ownerName, long created, boolean friendlyFire) {
        this.name = name;
        this.tag = tag;
        this.owner = owner;
        this.created = created;
        this.friendlyFire = friendlyFire;
        roles.put(owner, ClanRole.LEADER);
        names.put(owner, ownerName);
    }

    /** Lower-case key used for lookups. */
    public String id() {
        return key(name);
    }

    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String tag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public UUID owner() {
        return owner;
    }

    public long created() {
        return created;
    }

    public boolean friendlyFire() {
        return friendlyFire;
    }

    public void setFriendlyFire(boolean friendlyFire) {
        this.friendlyFire = friendlyFire;
    }

    public Map<UUID, ClanRole> roles() {
        return roles;
    }

    public int size() {
        return roles.size();
    }

    public boolean isMember(UUID id) {
        return roles.containsKey(id);
    }

    public ClanRole role(UUID id) {
        return roles.getOrDefault(id, ClanRole.MEMBER);
    }

    public String memberName(UUID id) {
        return names.getOrDefault(id, "?");
    }

    public void addMember(UUID id, String memberName) {
        roles.put(id, ClanRole.MEMBER);
        names.put(id, memberName);
    }

    public void removeMember(UUID id) {
        roles.remove(id);
        names.remove(id);
    }

    public void setRole(UUID id, ClanRole role) {
        if (roles.containsKey(id)) {
            roles.put(id, role);
        }
    }

    public void updateName(UUID id, String memberName) {
        if (roles.containsKey(id)) {
            names.put(id, memberName);
        }
    }

    /** Hands the clan to another member; the old leader becomes an officer. */
    public void transferTo(UUID newOwner) {
        if (!roles.containsKey(newOwner)) {
            return;
        }
        roles.put(owner, ClanRole.OFFICER);
        roles.put(newOwner, ClanRole.LEADER);
        owner = newOwner;
    }

    public UUID findMember(String memberName) {
        for (Map.Entry<UUID, String> entry : names.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(memberName)) {
                return entry.getKey();
            }
        }
        return null;
    }
}
