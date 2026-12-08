package net.revon.revonmc.kits.api;

import org.bukkit.entity.Player;
import net.revon.revonmc.kits.RevonKits;
import net.revon.revonmc.kits.managers.MessagesManager;
import net.revon.revonmc.kits.managers.PlayerDataManager;
import net.revon.revonmc.kits.model.Kit;
import net.revon.revonmc.kits.utils.PlayerUtils;

public class PlayerKitsAPI {

    private static RevonKits plugin;
    public PlayerKitsAPI(RevonKits plugin){
        this.plugin = plugin;
    }

    public static RevonKits getPlugin() {
        return plugin;
    }

    public static String getKitCooldown(Player player, String kitName){
        Kit kit = plugin.getKitsManager().getKitByName(kitName);
        MessagesManager messagesManager = plugin.getMessagesManager();

        if(kit == null){
            return null;
        }

        PlayerDataManager playerDataManager = plugin.getPlayerDataManager();
        long playerCooldown = playerDataManager.getKitCooldown(player,kit.getName());
        if(kit.getCooldown() != 0 && !PlayerUtils.isPlayerKitsAdmin(player)){
            String timeStringMillisDif = playerDataManager.getKitCooldownString(playerCooldown);
            if(!timeStringMillisDif.isEmpty()) {
                return timeStringMillisDif;
            }
        }

        return messagesManager.getCooldownPlaceholderReady();
    }

    public static String getOneTimeReady(Player player, String kitName){
        Kit kit = plugin.getKitsManager().getKitByName(kitName);
        if(kit == null){
            return null;
        }

        boolean oneTime = plugin.getPlayerDataManager().isKitOneTime(player,kitName);
        if(oneTime){
            return "yes";
        }else{
            return "no";
        }
    }
}
