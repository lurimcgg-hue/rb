package net.revon.revonmc;

import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AntiOP: anyone who is not whitelisted and types /op or /deop is kicked.
 * The whitelisted accounts (antiop.yml) are also the only "owners" who can manage AntiOP and AntiCmd.
 */
public final class AntiOpManager extends ProtectionBase {

    private static final Set<String> OP = Set.of("op", "minecraft:op");
    private static final Set<String> DEOP = Set.of("deop", "minecraft:deop");
    private static final Set<String> EXECUTE = Set.of("execute", "minecraft:execute");
    private static final Pattern RUN_OP = Pattern.compile("\\brun\\s+(?:minecraft:)?(de)?op\\b");
    private static final Set<String> HIDDEN = Set.of("antiop", "anticmd", "revonmc:antiop", "revonmc:anticmd");

    private boolean stripOp;

    public AntiOpManager(RevonMC plugin) {
        super(plugin, "antiop");
        reload();
    }

    @Override
    protected void onReload(FileConfiguration c) {
        this.stripOp = c.getBoolean("strip-op-on-join", false);
    }

    /** Console, RCON and whitelisted players. */
    public boolean isOwner(CommandSender sender) {
        if (sender instanceof Player player) {
            return isWhitelisted(player);
        }
        return sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!enabled) {
            return;
        }
        String message = event.getMessage();
        if (message.length() < 3) {
            return;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        int end = lower.indexOf(' ');
        String label = end == -1 ? lower.substring(1) : lower.substring(1, end);

        String attempted;
        if (OP.contains(label)) {
            attempted = "op";
        } else if (DEOP.contains(label)) {
            attempted = "deop";
        } else if (EXECUTE.contains(label)) {
            Matcher matcher = RUN_OP.matcher(lower);
            if (!matcher.find()) {
                return;
            }
            attempted = matcher.group(1) != null ? "deop" : "op";
        } else {
            return;
        }

        Player player = event.getPlayer();
        if (isWhitelisted(player)) {
            return;
        }
        event.setCancelled(true);
        String reason = plugin.cfg(key).getString(
                attempted.equals("op") ? "reason-op" : "reason-deop", "AntiOP: /" + attempted);
        punish(player, reason, "/" + attempted);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!enabled || !stripOp) {
            return;
        }
        Player player = event.getPlayer();
        if (player.isOp() && !isWhitelisted(player)) {
            player.setOp(false);
            plugin.getLogger().warning("AntiOP removed OP from " + player.getName() + " (not whitelisted).");
        }
    }

    /** Hide /antiop and /anticmd from everyone who is not an owner. */
    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (isWhitelisted(event.getPlayer())) {
            return;
        }
        event.getCommands().removeIf(name -> HIDDEN.contains(name.toLowerCase(Locale.ROOT)));
    }
}
