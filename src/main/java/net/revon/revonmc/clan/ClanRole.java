package net.revon.revonmc.clan;

import java.util.Locale;

public enum ClanRole {
    MEMBER, OFFICER, LEADER;

    public boolean atLeast(ClanRole other) {
        return ordinal() >= other.ordinal();
    }

    public static ClanRole parse(String text) {
        if (text != null) {
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        return MEMBER;
    }
}
