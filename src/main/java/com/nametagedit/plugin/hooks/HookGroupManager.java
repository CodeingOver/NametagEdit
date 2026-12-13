package com.nametagedit.plugin.hooks;

import com.nametagedit.plugin.NametagHandler;
import lombok.AllArgsConstructor;
import org.anjocaido.groupmanager.events.GMUserEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;

@AllArgsConstructor
public class HookGroupManager implements Listener {

    private final NametagHandler handler;

    @EventHandler
    public void onGMUserEvent(GMUserEvent event) {
        Player player = event.getUser().getBukkitPlayer();
        if (player != null && handler.getPlugin().isEnabled()) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (player.isOnline()) {
                        handler.applyTagToPlayer(player, false);
                    }
                }
            }.runTaskLater(handler.getPlugin(), 2L);
        }
    }

}