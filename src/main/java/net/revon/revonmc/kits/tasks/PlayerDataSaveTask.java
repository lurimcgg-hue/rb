package net.revon.revonmc.kits.tasks;

import org.bukkit.scheduler.BukkitRunnable;
import net.revon.revonmc.kits.RevonKits;

public class PlayerDataSaveTask {

	private RevonKits plugin;
	private boolean end;
	public PlayerDataSaveTask(RevonKits plugin) {
		this.plugin = plugin;
		this.end = false;
	}
	
	public void end() {
		end = true;
	}
	
	public void start(int seconds) {
		long ticks = seconds* 20L;
		
		new BukkitRunnable() {
			@Override
			public void run() {
				if(end) {
					this.cancel();
				}else {
					execute();
				}
			}
			
		}.runTaskTimerAsynchronously(plugin, 0L, ticks);
	}
	
	public void execute() {
		plugin.getConfigsManager().getPlayersConfigManager().saveConfigs();
	}
}
