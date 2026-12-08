package net.revon.revonmc.kits.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import net.revon.revonmc.kits.RevonKits;
import net.revon.revonmc.kits.managers.InventoryManager;
import net.revon.revonmc.kits.managers.MessagesManager;
import net.revon.revonmc.kits.model.inventory.InventoryPlayer;
import net.revon.revonmc.kits.utils.InventoryUtils;

public class PlayerListener implements Listener {

    private RevonKits plugin;
    public PlayerListener(RevonKits plugin){
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event){
        Player player = event.getPlayer();
        plugin.getPlayerDataManager().manageJoin(player);
    }

    @EventHandler
    public void onLeave(PlayerQuitEvent event){
        plugin.getPlayerDataManager().manageLeave(event.getPlayer());
    }

    @EventHandler
    public void closeInventory(InventoryCloseEvent event){
        Player player = (Player) event.getPlayer();
        plugin.getInventoryManager().removeInventoryPlayer(player);
    }

    @EventHandler
    public void clickInventory(InventoryClickEvent event){
        Player player = (Player) event.getWhoClicked();
        InventoryManager invManager = plugin.getInventoryManager();
        InventoryPlayer inventoryPlayer = invManager.getInventoryPlayer(player);
        if(inventoryPlayer != null) {
            event.setCancelled(true);
            if(event.getCurrentItem() == null || event.getSlotType() == null){
                return;
            }

            if(event.getClickedInventory().equals(InventoryUtils.getTopInventory(player))) {
                ClickType clickType = event.getClick();
                invManager.clickInventory(inventoryPlayer,event.getCurrentItem(),clickType);
            }
        }
    }
}
