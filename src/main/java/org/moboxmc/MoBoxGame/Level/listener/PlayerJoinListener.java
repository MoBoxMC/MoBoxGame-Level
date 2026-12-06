package org.moboxmc.MoBoxGame.Level.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.moboxmc.MoBoxGame.Level.MoBoxGameLevel;

/**
 * 玩家进入服务器时创建或更新积分账户。
 */
public final class PlayerJoinListener implements Listener {
    private final MoBoxGameLevel plugin;

    public PlayerJoinListener(MoBoxGameLevel plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR,ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.ensureAccountAsync(event.getPlayer().getUniqueId(),event.getPlayer().getName());
    }
}