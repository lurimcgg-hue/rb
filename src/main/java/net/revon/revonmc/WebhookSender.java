package net.revon.revonmc;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

/**
 * Sends reports to Discord webhooks (webhook.yml). Everything runs off the main thread,
 * nothing is created while the webhook is disabled, and command logs are batched (no rate-limit spam).
 */
public final class WebhookSender {

    private static final int MAX_LINES = 100;
    private static final int MAX_CHARS = 1800;

    private final RevonMC plugin;
    private volatile HttpClient client;

    // command log queue (guarded by "queue")
    private final List<String> queue = new ArrayList<>();
    private boolean flushScheduled;
    private String queueUrl = "";
    private String queueUser = "";
    private String queueAvatar = "";

    public WebhookSender(RevonMC plugin) {
        this.plugin = plugin;
    }

    private String validUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (!url.startsWith("https://")) {
            plugin.getLogger().warning("Webhook url in webhook.yml is missing or is not a valid https link.");
            return null;
        }
        return url;
    }

    /** AntiOP / AntiCMD report. @param type "AntiOP" or "AntiCMD" */
    public void sendKick(String type, String player, String reason) {
        FileConfiguration c = plugin.cfg("webhook");
        if (!c.getBoolean("enabled", false)) {
            return;
        }
        String url = validUrl(c.getString("url", ""));
        if (url == null) {
            return;
        }
        String text = c.getString("template", "")
                .replace("{type}", type)
                .replace("{player}", player)
                .replace("{reason}", reason);
        int color = Text.parseColor(c.getString("color", "#FF5555"), NamedTextColor.RED).value();
        String json = json(c.getString("username", ""), c.getString("avatar-url", ""),
                text, c.getBoolean("use-embed", true), color);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> post(url, json));
    }

    /** Commands typed by players with revon.v.cmd. Lines are grouped and sent 2 seconds later. */
    public void logCommand(String player, String message) {
        FileConfiguration c = plugin.cfg("webhook");
        if (!c.getBoolean("enabled", false)) {
            return;
        }
        ConfigurationSection log = c.getConfigurationSection("command-log");
        if (log == null || !log.getBoolean("enabled", true)) {
            return;
        }

        String lower = message.toLowerCase(Locale.ROOT);
        int end = lower.indexOf(' ');
        String label = end == -1 ? lower : lower.substring(0, end);
        if (label.startsWith("/")) {
            label = label.substring(1);
        }
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        for (String ignored : log.getStringList("ignore")) {
            if (ignored.trim().equalsIgnoreCase(label)) {
                return; // e.g. /login <password>
            }
        }

        String url = log.getString("url", "").trim();
        if (url.isEmpty()) {
            url = c.getString("url", "");
        }
        url = validUrl(url);
        if (url == null) {
            return;
        }
        String shown = message.length() > 400 ? message.substring(0, 400) : message;
        String line = log.getString("template", "{player}: {command}")
                .replace("{player}", player)
                .replace("{command}", shown);
        String username = log.getString("username", c.getString("username", ""));
        String avatar = log.getString("avatar-url", c.getString("avatar-url", ""));

        synchronized (queue) {
            if (queue.size() < MAX_LINES) {
                queue.add(line);
            }
            queueUrl = url;
            queueUser = username;
            queueAvatar = avatar;
            if (!flushScheduled) {
                flushScheduled = true;
                plugin.getServer().getScheduler().runTaskLaterAsynchronously(plugin, this::flush, 40L);
            }
        }
    }

    private void flush() {
        List<String> lines;
        String url;
        String user;
        String avatar;
        synchronized (queue) {
            lines = new ArrayList<>(queue);
            queue.clear();
            flushScheduled = false;
            url = queueUrl;
            user = queueUser;
            avatar = queueAvatar;
        }
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() + line.length() + 1 > MAX_CHARS) {
                post(url, json(user, avatar, sb.toString(), false, 0));
                sb.setLength(0);
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line);
        }
        if (sb.length() > 0) {
            post(url, json(user, avatar, sb.toString(), false, 0));
        }
    }

    private static String json(String username, String avatar, String text, boolean embed, int color) {
        StringBuilder sb = new StringBuilder(256).append('{');
        if (username != null && !username.isBlank()) {
            sb.append("\"username\":").append(quote(username)).append(',');
        }
        if (avatar != null && !avatar.isBlank()) {
            sb.append("\"avatar_url\":").append(quote(avatar)).append(',');
        }
        sb.append("\"allowed_mentions\":{\"parse\":[]},");
        if (embed) {
            sb.append("\"embeds\":[{\"description\":").append(quote(text))
                    .append(",\"color\":").append(color)
                    .append(",\"timestamp\":").append(quote(Instant.now().toString()))
                    .append("}]");
        } else {
            sb.append("\"content\":").append(quote(text));
        }
        return sb.append('}').toString();
    }

    private void post(String url, String json) {
        try {
            HttpClient http = client;
            if (http == null) {
                http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
                client = http;
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 400) {
                plugin.getLogger().warning("Discord webhook returned HTTP " + response.statusCode());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not send the Discord webhook: " + ex.getMessage());
        }
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
