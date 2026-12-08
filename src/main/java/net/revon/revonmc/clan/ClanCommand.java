package net.revon.revonmc.clan;

import net.revon.revonmc.RevonMC;
import net.revon.revonmc.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /clan and /cc (clan chat). */
public final class ClanCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("create", "disband", "invite", "accept", "deny", "leave", "kick",
            "promote", "demote", "transfer", "info", "list", "members", "tag", "rename", "ff", "chat", "help", "admin");

    private final RevonMC plugin;
    private final ClanManager manager;
    private final ClanListener listener;
    private final java.util.Map<UUID, Long> disbandConfirm = new java.util.HashMap<>();

    public ClanCommand(RevonMC plugin, ClanManager manager, ClanListener listener) {
        this.plugin = plugin;
        this.manager = manager;
        this.listener = listener;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("revon.clan.use")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        if (command.getName().equalsIgnoreCase("cc")) {
            if (!(sender instanceof Player player)) {
                plugin.send(sender, "players-only");
                return true;
            }
            chat(player, args);
            return true;
        }
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        String[] rest = args.length <= 1 ? new String[0] : Arrays.copyOfRange(args, 1, args.length);

        if (sub.equals("admin")) {
            admin(sender, rest);
            return true;
        }
        if (sub.equals("info") && rest.length == 1) {
            Clan target = manager.byName(rest[0]);
            if (target == null) {
                target = manager.byTag(rest[0]);
            }
            if (target == null) {
                plugin.send(sender, "clan-unknown", "{name}", rest[0]);
            } else {
                info(sender, target);
            }
            return true;
        }
        if (sub.equals("list")) {
            list(sender, rest);
            return true;
        }
        if (sub.equals("help")) {
            help(sender);
            return true;
        }
        if (!(sender instanceof Player player)) {
            plugin.send(sender, "players-only");
            return true;
        }
        switch (sub) {
            case "create" -> create(player, rest);
            case "disband" -> disband(player, rest);
            case "invite" -> invite(player, rest);
            case "accept", "join" -> accept(player, rest);
            case "deny", "decline" -> deny(player);
            case "leave" -> leave(player);
            case "kick" -> kick(player, rest);
            case "promote" -> promote(player, rest, true);
            case "demote" -> promote(player, rest, false);
            case "transfer" -> transfer(player, rest);
            case "info" -> {
                Clan own = manager.clanOf(player.getUniqueId());
                if (own == null) {
                    plugin.send(player, "clan-not-in");
                } else {
                    info(player, own);
                }
            }
            case "members" -> members(player);
            case "tag" -> tag(player, rest);
            case "rename" -> rename(player, rest);
            case "ff", "friendlyfire" -> friendlyFire(player);
            case "chat", "c" -> chat(player, rest);
            default -> help(player);
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private void help(CommandSender sender) {
        FileConfiguration c = plugin.cfg("clan");
        for (String line : c.getStringList("help")) {
            sender.sendMessage(Text.color(line));
        }
    }

    private Clan ownClan(Player player) {
        Clan clan = manager.clanOf(player.getUniqueId());
        if (clan == null) {
            plugin.send(player, "clan-not-in");
        }
        return clan;
    }

    private boolean needRole(Player player, Clan clan, ClanRole role) {
        if (clan.role(player.getUniqueId()).atLeast(role)) {
            return true;
        }
        plugin.send(player, role == ClanRole.LEADER ? "clan-leader-only" : "clan-officer-only");
        return false;
    }

    private void notifyClan(Clan clan, String key, String... replacements) {
        for (UUID id : clan.roles().keySet()) {
            Player member = Bukkit.getPlayer(id);
            if (member != null) {
                plugin.send(member, key, replacements);
            }
        }
    }

    private String roleName(ClanRole role) {
        return plugin.cfg("clan").getString("roles." + role.name().toLowerCase(Locale.ROOT), role.name());
    }

    private String nameError(String key) {
        return key;
    }

    // ------------------------------------------------------------------ sub commands

    private void create(Player player, String[] args) {
        if (!player.hasPermission("revon.clan.create")) {
            plugin.send(player, "no-permission");
            return;
        }
        if (manager.clanOf(player.getUniqueId()) != null) {
            plugin.send(player, "clan-already-in");
            return;
        }
        if (args.length < 2) {
            plugin.send(player, "clan-usage-create");
            return;
        }
        String nameProblem = manager.checkName(args[0], null);
        if (nameProblem != null) {
            plugin.send(player, nameError(nameProblem), "{min}", String.valueOf(manager.nameMin()),
                    "{max}", String.valueOf(manager.nameMax()));
            return;
        }
        String tagProblem = manager.checkTag(args[1], null);
        if (tagProblem != null) {
            plugin.send(player, tagProblem, "{min}", String.valueOf(manager.tagMin()),
                    "{max}", String.valueOf(manager.tagMax()));
            return;
        }
        Clan clan = manager.create(player, args[0], args[1]);
        plugin.send(player, "clan-created", "{name}", clan.name(), "{tag}", clan.tag());
        if (plugin.cfg("clan").getBoolean("announce-create", true)) {
            Bukkit.broadcast(plugin.msg("clan-created-broadcast", "{player}", player.getName(),
                    "{name}", clan.name(), "{tag}", clan.tag()));
        }
    }

    private void disband(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.LEADER)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long asked = disbandConfirm.get(player.getUniqueId());
        if (args.length == 0 || !args[0].equalsIgnoreCase("confirm") || asked == null || now - asked > 15000L) {
            disbandConfirm.put(player.getUniqueId(), now);
            plugin.send(player, "clan-disband-confirm");
            return;
        }
        disbandConfirm.remove(player.getUniqueId());
        notifyClan(clan, "clan-disbanded", "{name}", clan.name());
        manager.disband(clan);
    }

    private void invite(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.OFFICER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, "clan-usage-invite");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            plugin.send(player, "player-not-found");
            return;
        }
        if (manager.clanOf(target.getUniqueId()) != null) {
            plugin.send(player, "clan-target-in-clan", "{player}", target.getName());
            return;
        }
        if (clan.size() >= manager.maxMembers()) {
            plugin.send(player, "clan-full", "{max}", String.valueOf(manager.maxMembers()));
            return;
        }
        manager.invite(clan, target, player.getName());
        plugin.send(player, "clan-invited-sender", "{player}", target.getName());
        plugin.send(target, "clan-invited-target", "{clan}", clan.name(), "{inviter}", player.getName(),
                "{seconds}", String.valueOf(manager.inviteSeconds()));
    }

    private void accept(Player player, String[] args) {
        if (manager.clanOf(player.getUniqueId()) != null) {
            plugin.send(player, "clan-already-in");
            return;
        }
        List<Clan> pending = manager.pendingInvites(player);
        if (pending.isEmpty()) {
            plugin.send(player, "clan-accept-none");
            return;
        }
        Clan chosen = null;
        if (args.length >= 1) {
            for (Clan clan : pending) {
                if (clan.name().equalsIgnoreCase(args[0])) {
                    chosen = clan;
                }
            }
            if (chosen == null) {
                plugin.send(player, "clan-accept-none");
                return;
            }
        } else if (pending.size() == 1) {
            chosen = pending.get(0);
        } else {
            StringBuilder names = new StringBuilder();
            for (Clan clan : pending) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(clan.name());
            }
            plugin.send(player, "clan-accept-multiple", "{clans}", names.toString());
            return;
        }
        if (chosen.size() >= manager.maxMembers()) {
            plugin.send(player, "clan-full", "{max}", String.valueOf(manager.maxMembers()));
            return;
        }
        manager.join(chosen, player);
        plugin.send(player, "clan-joined", "{clan}", chosen.name());
        notifyClan(chosen, "clan-member-joined", "{player}", player.getName());
    }

    private void deny(Player player) {
        if (manager.pendingInvites(player).isEmpty()) {
            plugin.send(player, "clan-accept-none");
            return;
        }
        manager.clearInvites(player);
        plugin.send(player, "clan-deny-done");
    }

    private void leave(Player player) {
        Clan clan = ownClan(player);
        if (clan == null) {
            return;
        }
        if (clan.role(player.getUniqueId()) == ClanRole.LEADER) {
            plugin.send(player, "clan-leave-leader");
            return;
        }
        manager.remove(clan, player.getUniqueId());
        plugin.send(player, "clan-left", "{clan}", clan.name());
        notifyClan(clan, "clan-member-left", "{player}", player.getName());
    }

    private void kick(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.OFFICER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, "clan-usage-kick");
            return;
        }
        UUID target = clan.findMember(args[0]);
        if (target == null) {
            plugin.send(player, "clan-not-member", "{player}", args[0]);
            return;
        }
        ClanRole mine = clan.role(player.getUniqueId());
        if (target.equals(player.getUniqueId()) || clan.role(target).atLeast(mine)) {
            plugin.send(player, "clan-cannot-target");
            return;
        }
        String targetName = clan.memberName(target);
        manager.remove(clan, target);
        plugin.send(player, "clan-kicked-sender", "{player}", targetName);
        Player online = Bukkit.getPlayer(target);
        if (online != null) {
            plugin.send(online, "clan-kicked-target", "{clan}", clan.name());
        }
        notifyClan(clan, "clan-member-kicked", "{player}", targetName);
    }

    private void promote(Player player, String[] args, boolean up) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.LEADER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, up ? "clan-usage-promote" : "clan-usage-demote");
            return;
        }
        UUID target = clan.findMember(args[0]);
        if (target == null) {
            plugin.send(player, "clan-not-member", "{player}", args[0]);
            return;
        }
        ClanRole current = clan.role(target);
        if (target.equals(player.getUniqueId()) || current == ClanRole.LEADER) {
            plugin.send(player, "clan-cannot-target");
            return;
        }
        if (up && current == ClanRole.OFFICER) {
            plugin.send(player, "clan-promote-max");
            return;
        }
        if (!up && current == ClanRole.MEMBER) {
            plugin.send(player, "clan-demote-min");
            return;
        }
        ClanRole next = up ? ClanRole.OFFICER : ClanRole.MEMBER;
        clan.setRole(target, next);
        manager.save();
        notifyClan(clan, up ? "clan-promoted" : "clan-demoted", "{player}", clan.memberName(target),
                "{role}", roleName(next));
    }

    private void transfer(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.LEADER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, "clan-usage-transfer");
            return;
        }
        UUID target = clan.findMember(args[0]);
        if (target == null) {
            plugin.send(player, "clan-not-member", "{player}", args[0]);
            return;
        }
        if (target.equals(player.getUniqueId())) {
            plugin.send(player, "clan-cannot-target");
            return;
        }
        clan.transferTo(target);
        manager.save();
        notifyClan(clan, "clan-transferred", "{player}", clan.memberName(target));
    }

    private void tag(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.LEADER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, "clan-usage-tag");
            return;
        }
        String problem = manager.checkTag(args[0], clan);
        if (problem != null) {
            plugin.send(player, problem, "{min}", String.valueOf(manager.tagMin()),
                    "{max}", String.valueOf(manager.tagMax()));
            return;
        }
        clan.setTag(args[0]);
        manager.save();
        notifyClan(clan, "clan-tag-changed", "{tag}", clan.tag());
    }

    private void rename(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.LEADER)) {
            return;
        }
        if (args.length < 1) {
            plugin.send(player, "clan-usage-rename");
            return;
        }
        String problem = manager.checkName(args[0], clan);
        if (problem != null) {
            plugin.send(player, problem, "{min}", String.valueOf(manager.nameMin()),
                    "{max}", String.valueOf(manager.nameMax()));
            return;
        }
        manager.rename(clan, args[0]);
        notifyClan(clan, "clan-renamed", "{name}", clan.name());
    }

    private void friendlyFire(Player player) {
        Clan clan = ownClan(player);
        if (clan == null || !needRole(player, clan, ClanRole.OFFICER)) {
            return;
        }
        clan.setFriendlyFire(!clan.friendlyFire());
        manager.save();
        notifyClan(clan, clan.friendlyFire() ? "clan-ff-on" : "clan-ff-off");
    }

    private void chat(Player player, String[] args) {
        Clan clan = ownClan(player);
        if (clan == null) {
            return;
        }
        if (args.length == 0) {
            boolean on = manager.toggleChat(player.getUniqueId());
            plugin.send(player, on ? "clan-chat-on" : "clan-chat-off");
            return;
        }
        listener.sendClanChat(player, clan, String.join(" ", args));
    }

    private void info(CommandSender sender, Clan clan) {
        Player leader = Bukkit.getPlayer(clan.owner());
        String leaderName = leader != null ? leader.getName() : clan.memberName(clan.owner());
        String date = new SimpleDateFormat("yyyy-MM-dd").format(new Date(clan.created()));
        String ff = plugin.cfg("clan").getString(clan.friendlyFire() ? "state.on" : "state.off", "");
        for (String line : plugin.cfg("clan").getStringList("info")) {
            sender.sendMessage(Text.color(line
                    .replace("{name}", clan.name())
                    .replace("{tag}", clan.tag())
                    .replace("{leader}", leaderName)
                    .replace("{members}", String.valueOf(clan.size()))
                    .replace("{max}", String.valueOf(manager.maxMembers()))
                    .replace("{online}", String.valueOf(manager.onlineCount(clan)))
                    .replace("{created}", date)
                    .replace("{ff}", ff)));
        }
    }

    private void members(Player player) {
        Clan clan = ownClan(player);
        if (clan == null) {
            return;
        }
        plugin.send(player, "clan-members-header", "{name}", clan.name(), "{count}", String.valueOf(clan.size()));
        for (ClanRole role : new ClanRole[]{ClanRole.LEADER, ClanRole.OFFICER, ClanRole.MEMBER}) {
            for (UUID id : clan.roles().keySet()) {
                if (clan.role(id) != role) {
                    continue;
                }
                Player online = Bukkit.getPlayer(id);
                String status = plugin.cfg("clan").getString(online != null ? "state.online" : "state.offline", "");
                plugin.send(player, "clan-members-entry", "{role}", roleName(role),
                        "{player}", clan.memberName(id), "{status}", status);
            }
        }
    }

    private void list(CommandSender sender, String[] args) {
        List<Clan> sorted = new ArrayList<>(manager.all());
        if (sorted.isEmpty()) {
            plugin.send(sender, "clan-list-empty");
            return;
        }
        sorted.sort((a, b) -> Integer.compare(b.size(), a.size()));
        int perPage = 8;
        int pages = (sorted.size() + perPage - 1) / perPage;
        int page = 1;
        if (args.length >= 1) {
            try {
                page = Math.max(1, Math.min(pages, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
                page = 1;
            }
        }
        plugin.send(sender, "clan-list-header", "{page}", String.valueOf(page), "{pages}", String.valueOf(pages));
        for (int i = (page - 1) * perPage; i < Math.min(sorted.size(), page * perPage); i++) {
            Clan clan = sorted.get(i);
            plugin.send(sender, "clan-list-entry", "{name}", clan.name(), "{tag}", clan.tag(),
                    "{members}", String.valueOf(clan.size()));
        }
    }

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("revon.clan.admin")) {
            plugin.send(sender, "no-permission");
            return;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("disband")) {
            Clan clan = manager.byName(args[1]);
            if (clan == null) {
                plugin.send(sender, "clan-unknown", "{name}", args[1]);
                return;
            }
            notifyClan(clan, "clan-disbanded", "{name}", clan.name());
            manager.disband(clan);
            plugin.send(sender, "clan-admin-disbanded", "{name}", clan.name());
            return;
        }
        plugin.send(sender, "clan-usage-admin");
    }

    // ------------------------------------------------------------------ tab complete

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("cc")) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(SUBS);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "invite" -> Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
                case "kick", "promote", "demote", "transfer" -> {
                    if (sender instanceof Player player) {
                        Clan clan = manager.clanOf(player.getUniqueId());
                        if (clan != null) {
                            clan.roles().keySet().forEach(id -> options.add(clan.memberName(id)));
                        }
                    }
                }
                case "info", "accept", "join" -> manager.all().forEach(c -> options.add(c.name()));
                case "disband" -> options.add("confirm");
                case "admin" -> options.add("disband");
                default -> {
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin")) {
            manager.all().forEach(c -> options.add(c.name()));
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
