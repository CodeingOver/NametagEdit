package com.nametagedit.plugin;

import com.nametagedit.plugin.api.data.FakeTeam;
import com.nametagedit.plugin.packets.PacketWrapper;
import lombok.AllArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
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
        return reset(player, decache(player));
    }

    private FakeTeam reset(String player, FakeTeam fakeTeam) {
        if (fakeTeam == null) {
            return null;
        }

        boolean removed;
        synchronized (fakeTeam.getMembers()) {
            removed = fakeTeam.getMembers().remove(player);
        }

        if (removed) {
            Player removing = Bukkit.getPlayerExact(player);
            String resolvedName = removing != null ? removing.getName() : player;
            boolean delete = removePlayerFromTeamPackets(fakeTeam, resolvedName);

            plugin.debug(resolvedName + " was removed from " + fakeTeam.getName());
            if (delete) {
                removeTeamPackets(fakeTeam);
                TEAMS.remove(fakeTeam.getName());
                FakeTeam.removeCreatedTeamName(fakeTeam.getName());
                plugin.debug("FakeTeam " + fakeTeam.getName() + " has been deleted. Size: " + TEAMS.size());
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
            new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 0, membersSnapshot, fakeTeam.isVisible()).send(player);
        }
    }

    void reset() {
        for (FakeTeam fakeTeam : new ArrayList<>(TEAMS.values())) {
            List<String> membersSnapshot;
            synchronized (fakeTeam.getMembers()) {
                membersSnapshot = new ArrayList<>(fakeTeam.getMembers());
            }
            if (!membersSnapshot.isEmpty()) {
                removePlayerFromTeamPackets(fakeTeam, membersSnapshot);
            }
            removeTeamPackets(fakeTeam);
            FakeTeam.removeCreatedTeamName(fakeTeam.getName());
        }
        CACHED_FAKE_TEAMS.clear();
        TEAMS.clear();
    }

    // ==============================================================
    // Below are private methods to construct a new Scoreboard packet
    // ==============================================================
    private void removeTeamPackets(FakeTeam fakeTeam) {
        new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 1, new ArrayList<>(), fakeTeam.isVisible()).send();
    }

    private boolean removePlayerFromTeamPackets(FakeTeam fakeTeam, String... players) {
        return removePlayerFromTeamPackets(fakeTeam, Arrays.asList(players));
    }

    private boolean removePlayerFromTeamPackets(FakeTeam fakeTeam, List<String> players) {
        new PacketWrapper(fakeTeam.getName(), 4, players).send();
        synchronized (fakeTeam.getMembers()) {
            fakeTeam.getMembers().removeAll(players);
            return fakeTeam.getMembers().isEmpty();
        }
    }

    private void addTeamPackets(FakeTeam fakeTeam) {
        List<String> membersSnapshot;
        synchronized (fakeTeam.getMembers()) {
            membersSnapshot = new ArrayList<>(fakeTeam.getMembers());
        }
        new PacketWrapper(fakeTeam.getName(), fakeTeam.getPrefix(), fakeTeam.getSuffix(), 0, membersSnapshot, fakeTeam.isVisible()).send();
    }

    private void addPlayerToTeamPackets(FakeTeam fakeTeam, String player) {
        new PacketWrapper(fakeTeam.getName(), 3, Collections.singletonList(player)).send();
    }

}