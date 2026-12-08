package net.revon.revonmc.clan;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.revon.revonmc.RevonMC;
import net.revon.revonmc.Text;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * PlaceholderAPI expansion "revon":
 * %revon_clan% %revon_clan_tag% %revon_clan_formatted% (+ role, members, online, owner, has).
 */
public final class RevonExpansion extends PlaceholderExpansion {

    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.builder()
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final RevonMC plugin;
    private final ClanManager manager;

    public RevonExpansion(RevonMC plugin, ClanManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "revon";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Revon MC";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase(Locale.ROOT);
        if (!key.startsWith("clan")) {
            return null;
        }
        Clan clan = player == null ? null : manager.clanOf(player.getUniqueId());
        var cfg = plugin.cfg("clan");
        switch (key) {
            case "clan":
                return clan != null ? clan.name() : colorize(cfg.getString("placeholders.none-name", ""));
            case "clan_tag":
                return clan != null
                        ? colorize(cfg.getString("placeholders.tag", "{tag}").replace("{tag}", clan.tag()))
                        : colorize(cfg.getString("placeholders.none-tag", ""));
            case "clan_formatted":
                return clan != null
                        ? colorize(cfg.getString("placeholders.formatted", "&8[&6{tag}&8]")
                                .replace("{tag}", clan.tag()).replace("{name}", clan.name()))
                        : colorize(cfg.getString("placeholders.none-formatted", ""));
            case "clan_role":
                return clan != null
                        ? colorize(cfg.getString("roles." + clan.role(player.getUniqueId()).name().toLowerCase(Locale.ROOT), ""))
                        : "";
            case "clan_members":
                return clan != null ? String.valueOf(clan.size()) : "0";
            case "clan_online":
                return clan != null ? String.valueOf(manager.onlineCount(clan)) : "0";
            case "clan_owner":
                return clan != null ? clan.memberName(clan.owner()) : "";
            case "clan_has":
                return String.valueOf(clan != null);
            default:
                return null;
        }
    }

    /** &-codes (and &#RRGGBB) to the section-sign format every plugin understands. */
    private static String colorize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return SECTION.serialize(Text.color(text));
    }
}
