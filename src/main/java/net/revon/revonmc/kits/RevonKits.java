
package net.revon.revonmc.kits;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import java.io.File;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import net.revon.revonmc.kits.api.ExpansionPlayerKits;
import net.revon.revonmc.kits.api.PlayerKitsAPI;
import net.revon.revonmc.kits.configs.ConfigsManager;
import net.revon.revonmc.kits.database.MySQLConnection;
import net.revon.revonmc.kits.listeners.InventoryEditListener;
import net.revon.revonmc.kits.listeners.OtherListener;
import net.revon.revonmc.kits.listeners.PlayerListener;
import net.revon.revonmc.kits.managers.*;
import net.revon.revonmc.kits.managers.edit.InventoryEditManager;
import net.revon.revonmc.kits.tasks.InventoryUpdateTaskManager;
import net.revon.revonmc.kits.tasks.PlayerDataSaveTask;
import net.revon.revonmc.kits.versions.NMSManager;
import net.revon.revonmc.kits.utils.ServerVersion;

/**
 * Kits module of RevonMC (based on PlayerKits2 by Ajneb97, MIT license - see LICENSE-PlayerKits2).
 * RevonMC extends this class, so the whole plugin is a single jar / a single JavaPlugin.
 */
public abstract class RevonKits extends JavaPlugin {

    public String version = getDescription().getVersion();
    public static String prefix;
    public static ServerVersion serverVersion;

    private KitItemManager kitItemManager;
    private KitsManager kitsManager;
    private DependencyManager dependencyManager;
    private ConfigsManager configsManager;
    private MessagesManager messagesManager;
    private PlayerDataManager playerDataManager;
    private InventoryManager inventoryManager;
    private InventoryEditManager inventoryEditManager;
    private NMSManager nmsManager;
    private VerifyManager verifyManager;
    private MigrationManager migrationManager;

    private InventoryUpdateTaskManager inventoryUpdateTaskManager;
    private PlayerDataSaveTask playerDataSaveTask;
    private MySQLConnection mySQLConnection;

    /** Folder where the kits module keeps its files (plugins/RevonMC/kits-system). */
    public File getKitsFolder(){
        return new File(getDataFolder(),"kits-system");
    }

    /** Resource path prefix inside the jar for the kits module files. */
    public static final String KITS_RESOURCE_DIR = "kits-system";

    protected void enableKits(){
        setVersion();
        setPrefix();
        registerCommands();
        registerEvents();

        this.kitItemManager = new KitItemManager(this);
        this.inventoryManager = new InventoryManager(this);
        this.inventoryEditManager = new InventoryEditManager(this);
        this.kitsManager = new KitsManager(this);
        this.dependencyManager = new DependencyManager(this);
        this.nmsManager = new NMSManager(this);
        this.playerDataManager = new PlayerDataManager(this);

        this.configsManager = new ConfigsManager(this);
        this.configsManager.configure();

        this.migrationManager = new MigrationManager(this);

        this.inventoryUpdateTaskManager = new InventoryUpdateTaskManager(this);
        this.inventoryUpdateTaskManager.start();

        if(configsManager.getMainConfigManager().isMySQL()){
            mySQLConnection = new MySQLConnection(this);
            mySQLConnection.setupMySql();
        }else{
            reloadPlayerDataSaveTask();
        }

        new PlayerKitsAPI(this);
        if(getServer().getPluginManager().getPlugin("PlaceholderAPI") != null){
            new ExpansionPlayerKits(this).register();
        }

        this.verifyManager = new VerifyManager(this);
        this.verifyManager.verify();

        Bukkit.getConsoleSender().sendMessage(MessagesManager.getLegacyColoredMessage(prefix+"&6ᴋɪᴛꜱ ꜱʏꜱᴛᴇᴍ ᴇɴᴀʙʟᴇᴅ"));
    }

    protected void disableKits(){
        if(this.configsManager == null){
            return;
        }
        this.configsManager.getPlayersConfigManager().saveConfigs();

        if(mySQLConnection != null){
            mySQLConnection.shutdown();
        }

        Bukkit.getConsoleSender().sendMessage(MessagesManager.getLegacyColoredMessage(prefix+"&6ᴋɪᴛꜱ ꜱʏꜱᴛᴇᴍ ᴅɪꜱᴀʙʟᴇᴅ"));
    }

    public void registerCommands(){
        MainCommand mainCommand = new MainCommand(this);
        PluginCommand kit = this.getCommand("kit");
        if(kit != null){
            kit.setExecutor(mainCommand);
        }
    }

    public void registerEvents() {
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerListener(this), this);
        pm.registerEvents(new InventoryEditListener(this), this);
        pm.registerEvents(new OtherListener(), this);
    }

    public void reloadPlayerDataSaveTask() {
        if(playerDataSaveTask != null) {
            playerDataSaveTask.end();
        }
        playerDataSaveTask = new PlayerDataSaveTask(this);
        playerDataSaveTask.start(configsManager.getMainConfigManager().getConfig().getInt("player_data_save_time"));
    }

    public void setPrefix(){
        prefix = MessagesManager.getLegacyColoredMessage("&6ᴋɪᴛꜱʀᴇᴠᴏɴ&f» ");
    }

    public void setVersion(){
        String packageName = Bukkit.getServer().getClass().getPackage().getName();
        String minecraftVersion = ServerVersion.getMinecraftVersion();
        switch(minecraftVersion){
            case "1.20.5":
            case "1.20.6":
                serverVersion = ServerVersion.v1_20_R4;
                break;
            case "1.21":
            case "1.21.1":
                serverVersion = ServerVersion.v1_21_R1;
                break;
            case "1.21.2":
            case "1.21.3":
                serverVersion = ServerVersion.v1_21_R2;
                break;
            case "1.21.4":
                serverVersion = ServerVersion.v1_21_R3;
                break;
            case "1.21.5":
                serverVersion = ServerVersion.v1_21_R4;
                break;
            case "1.21.6":
            case "1.21.7":
            case "1.21.8":
                serverVersion = ServerVersion.v1_21_R5;
                break;
            case "1.21.9":
            case "1.21.10":
                serverVersion = ServerVersion.v1_21_R6;
                break;
            case "1.21.11":
                serverVersion = ServerVersion.v1_21_R7;
                break;
            case "26.1":
            case "26.1.1":
            case "26.1.2":
                serverVersion = ServerVersion.v26_1;
                break;
            case "26.2":
                serverVersion = ServerVersion.v26_2;
                break;
            case "26.3":
                serverVersion = ServerVersion.v26_3;
                break;
            default:
                try{
                    serverVersion = ServerVersion.valueOf(packageName.replace("org.bukkit.craftbukkit.", ""));
                }catch(Exception e){
                    serverVersion = ServerVersion.v26_3;
                }
        }
    }

    public KitItemManager getKitItemManager() {
        return kitItemManager;
    }

    public KitsManager getKitsManager() {
        return kitsManager;
    }

    public MessagesManager getMessagesManager() {
        return messagesManager;
    }

    public void setMessagesManager(MessagesManager messagesManager) {
        this.messagesManager = messagesManager;
    }

    public ConfigsManager getConfigsManager() {
        return configsManager;
    }

    public DependencyManager getDependencyManager() {
        return dependencyManager;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public InventoryManager getInventoryManager() {
        return inventoryManager;
    }

    public InventoryEditManager getInventoryEditManager() {
        return inventoryEditManager;
    }

    public MySQLConnection getMySQLConnection() {
        return mySQLConnection;
    }

    public NMSManager getNmsManager() {
        return nmsManager;
    }

    public VerifyManager getVerifyManager() {
        return verifyManager;
    }

    public MigrationManager getMigrationManager() {
        return migrationManager;
    }
}
