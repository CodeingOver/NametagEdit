package com.nametagedit.plugin;

import com.nametagedit.plugin.api.data.FakeTeam;
import com.nametagedit.plugin.packets.PacketWrapper;
import com.nametagedit.plugin.utils.Utils;
import lombok.AllArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@AllArgsConstructor
public class NametagManager {

    private final Map<String, FakeTeam> TEAMS = new ConcurrentHashMap<>();
    private final Map<String, FakeTeam> CACHED_FAKE_TEAMS = new ConcurrentHashMap<>();
    private final NametagEdit plugin;

    /**
     * Gets the current team given a prefix, suffix, visibility, and sort priority.
     * If there is no team similar to this, then a new team is created.
     */
    private FakeTeam getFakeTeam(String prefix, String suffix, boolean visible, int sortPriority) {
        return TEAMS.values().stream()
                .filter(fakeTeam -> fakeTeam.isSimilar(prefix, suffix, visible, sortPriority))
                .findFirst()
                .orElse(null);
    }

    /**
     * Adds a player to a FakeTeam. If they are already on this team,
     * we do NOT change that.
     */
    private void addPlayerToTeam(String player, String prefix, String suffix, int sortPriority, boolean playerTag, boolean visible) {
        Player adding = Bukkit.getPlayerExact(player);
        String resolvedName = adding != null ? adding.getName() : player;

        FakeTeam previous = getFakeTeam(resolvedName);

        if (previous != null && previous.isSimilar(prefix, suffix, visible, sortPriority)) {
            plugin.debug(resolvedName + " already belongs to a similar team (" + previous.getName() + ")");
            return;
        }

        reset(resolvedName);

        FakeTeam joining = getFakeTeam(prefix, suffix, visible, sortPriority);
        if (joining != null) {
            joining.addMember(resolvedName);
            addPlayerToTeamPackets(joining, resolvedName);
            plugin.debug("Using existing team for " + resolvedName);
        } else {
            joining = new FakeTeam(prefix, suffix, sortPriority, playerTag);
            joining.setVisible(visible);
            joining.addMember(resolvedName);
            TEAMS.put(joining.getName(), joining);
            addTeamPackets(joining);
            plugin.debug("Created FakeTeam " + joining.getName() + ". Size: " + TEAMS.size());
        }

        cache(resolvedName, joining);
        plugin.debug(resolvedName + " has been added to team " + joining.getName());
    }

    public FakeTeam reset(String player) {
        return reset(player, false);
    }

    public FakeTeam reset(String player, boolean excludePlayer) {
        return reset(player, decache(player), excludePlayer ? player : null);
    }

    private FakeTeam reset(String player, FakeTeam fakeTeam, String excludedRecipient) {
        if (fakeTeam == null) {
            return null;
        }

        boolean removed;
        List<String> remainingMembers;
        synchronized (fakeTeam.getMembers()) {
            removed = fakeTeam.getMembers().remove(player);
            remainingMembers = new ArrayList<>(fakeTeam.getMembers());
        }

        if (removed) {
            Collection<Player> recipients = getRecipients(excludedRecipient);
            boolean delete = remainingMembers.isEmpty();

            plugin.debug(player + " was removed from " + fakeTeam.getName());
            if (delete) {
                // Send METHOD_REMOVE (param=1) directly instead of METHOD_LEAVE (param=4).
                // On 1.20.5–1.21.11, clients strictly disconnect with Network Protocol Error
                // if METHOD_LEAVE arrives for a player whose client team state drifted.
                removeTeamPackets(fakeTeam, recipients);
                TEAMS.remove(fakeTeam.getName());
                FakeTeam.removeCreatedTeamName(fakeTeam.getName());
                plugin.debug("FakeTeam " + fakeTeam.getName() + " has been deleted. Size: " + TEAMS.size());
            } else {
                // Safely rebuild the team with remaining members instead of sending METHOD_LEAVE.
                removeTeamPackets(fakeTeam, recipients);
                addTeamPackets(fakeTeam, remainingMembers, recipients);
            }
        }

        return fakeTeam;
    }

    // ==============================================================
    // Below are public methods to modify the cache
    // ==============================================================
    private FakeTeam decache(String player) {
        return CACHED_FAKE_TEAMS.remove(player);
    }

    public FakeTeam getFakeTeam(String player) {
        return CACHED_FAKE_TEAMS.get(player);
    }

    private void cache(String player, FakeTeam fakeTeam) {
        CACHED_FAKE_TEAMS.put(player, fakeTeam);
    }

    // ==============================================================
    // Below are public methods to modify certain data
    // ==============================================================
    public void setNametag(String player, String prefix, String suffix) {
        setNametag(player, prefix, suffix, -1);
    }

    public void setNametag(String player, String prefix, String suffix, boolean visible) {
        setNametag(player, prefix, suffix, -1, false, visible);
    }

    void setNametag(String player, String prefix, String suffix, int sortPriority) {
        setNametag(player, prefix, suffix, sortPriority, false, true);
    }

    void setNametag(String player, String prefix, String suffix, int sortPriority, boolean playerTag, boolean visible) {
        addPlayerToTeam(player, prefix != null ? prefix : "", suffix != null ? suffix : "", sortPriority, playerTag, visible);
    }

    void sendTeams(Player player) {
        for (FakeTeam fakeTeam : TEAMS.values()) {
            List<String> membersSnapshot;
            synchronized (fakeTeam.getMembers()) {
                membersSnapshot = new ArrayList<>(fakeTeam.getMembers());
            }
            if (membersSnapshot.isEmpty()) {
                continue;
            }
            new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 0, membersSnapshot, fakeTeam.isVisible()).send(player);
        }
    }

    void reset() {
        for (FakeTeam fakeTeam : new ArrayList<>(TEAMS.values())) {
            removeTeamPackets(fakeTeam, getRecipients(null));
            FakeTeam.removeCreatedTeamName(fakeTeam.getName());
        }
        CACHED_FAKE_TEAMS.clear();
        TEAMS.clear();
    }

    private Collection<Player> getRecipients(String excludedPlayer) {
        List<Player> online = Utils.getOnline();
        if (excludedPlayer == null) {
            return online;
        }
        List<Player> filtered = new ArrayList<>(online.size());
        for (Player player : online) {
            if (player != null && !player.getName().equals(excludedPlayer)) {
                filtered.add(player);
            }
        }
        return filtered;
    }

    // ==============================================================
    // Below are private methods to construct a new Scoreboard packet
    // ==============================================================
    private void removeTeamPackets(FakeTeam fakeTeam, Collection<Player> recipients) {
        new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 1, new ArrayList<>(), fakeTeam.isVisible()).send(recipients);
    }

    private void addTeamPackets(FakeTeam fakeTeam) {
        List<String> membersSnapshot;
        synchronized (fakeTeam.getMembers()) {
            membersSnapshot = new ArrayList<>(fakeTeam.getMembers());
        }
        addTeamPackets(fakeTeam, membersSnapshot, getRecipients(null));
    }

    private void addTeamPackets(FakeTeam fakeTeam, List<String> membersSnapshot, Collection<Player> recipients) {
        if (membersSnapshot.isEmpty()) {
            return;
        }
        new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 0, membersSnapshot, fakeTeam.isVisible()).send(recipients);
    }

    private void addPlayerToTeamPackets(FakeTeam fakeTeam, String player) {
        new PacketWrapper(fakeTeam.getName(), 3, Collections.singletonList(player)).send();
    }

}