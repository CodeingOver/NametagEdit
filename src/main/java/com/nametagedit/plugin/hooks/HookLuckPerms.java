package com.nametagedit.plugin.hooks;

import com.nametagedit.plugin.NametagHandler;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.event.EventBus;
import net.luckperms.api.event.context.ContextUpdateEvent;
import net.luckperms.api.event.group.GroupDataRecalculateEvent;
import net.luckperms.api.event.sync.PostSyncEvent;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class HookLuckPerms implements Listener {

    private final NametagHandler handler;
    private final AtomicBoolean fullRefreshPending = new AtomicBoolean(false);

    public HookLuckPerms(NametagHandler handler) {
        this.handler = handler;
        LuckPerms luckPerms = Bukkit.getServicesManager().load(LuckPerms.class);
        if (luckPerms == null) {
            return;
        }
        EventBus eventBus = luckPerms.getEventBus();
        eventBus.subscribe(handler.getPlugin(), UserDataRecalculateEvent.class, this::onUserDataRecalculateEvent);
        eventBus.subscribe(handler.getPlugin(), GroupDataRecalculateEvent.class, this::onGroupDataRecalculateEvent);
        eventBus.subscribe(handler.getPlugin(), PostSyncEvent.class, this::onPostSyncEvent);
        eventBus.subscribe(handler.getPlugin(), ContextUpdateEvent.class, this::onContextUpdateEvent);
    }

    private void onUserDataRecalculateEvent(UserDataRecalculateEvent event) {
        schedulePlayerRefresh(event.getUser().getUniqueId());
    }

    private void onGroupDataRecalculateEvent(GroupDataRecalculateEvent event) {
        scheduleAllRefresh();
    }

    private void onPostSyncEvent(PostSyncEvent event) {
        scheduleAllRefresh();
    }

    private void onContextUpdateEvent(ContextUpdateEvent event) {
        event.getSubject(Player.class).ifPresent(player -> schedulePlayerRefresh(player.getUniqueId()));
    }

    private void schedulePlayerRefresh(UUID uuid) {
        if (!handler.getPlugin().isEnabled()) {
            return;
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    handler.applyTagToPlayer(player, false);
                }
            }
        }.runTaskLater(handler.getPlugin(), 2L);
    }

    private void scheduleAllRefresh() {
        if (!handler.getPlugin().isEnabled()) {
            return;
        }
        if (fullRefreshPending.compareAndSet(false, true)) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    fullRefreshPending.set(false);
                    handler.applyTags();
                }
            }.runTaskLater(handler.getPlugin(), 2L);
        }
    }

}
