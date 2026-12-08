package net.revon.revonmc;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Locale;

public final class Text {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static final String NORMAL = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private Text() {
    }

    public static Component color(String input) {
        return LEGACY.deserialize(input == null ? "" : input);
    }

    public static String smallCaps(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            int index = NORMAL.indexOf(c);
            sb.append(index >= 0 ? SMALL.charAt(index) : c);
        }
        return sb.toString();
    }

    public static TextColor parseColor(String input, TextColor fallback) {
        if (input == null || input.isBlank()) {
            return fallback;
        }
        String value = input.trim();
        if (value.startsWith("#")) {
            TextColor hex = TextColor.fromHexString(value);
            return hex != null ? hex : fallback;
        }
        TextColor named = NamedTextColor.NAMES.value(value.toLowerCase(Locale.ROOT));
        return named != null ? named : fallback;
    }

    /** Builds a sound from a vanilla key like "entity.experience_orb.pickup". Returns null if invalid. */
    public static Sound sound(String name, float volume, float pitch) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Sound.sound(Key.key(name.trim().toLowerCase(Locale.ROOT)), Sound.Source.MASTER, volume, pitch);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
