package com.nametagedit.plugin.packets;

import com.nametagedit.plugin.NametagHandler;
import com.nametagedit.plugin.utils.Utils;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class PacketWrapper {

    public String error;
    private final int param;
    private final Object packet;
    private final Object packetParams;
    private final List<Object> mojangPackets = new ArrayList<>();

    private static Method CraftChatMessage;
    @SuppressWarnings("rawtypes")
    private static Class<? extends Enum> typeEnumChatFormat;
    @SuppressWarnings("rawtypes")
    private static Enum RESET_COLOR;

    static {
        try {
            if (PacketAccessor.INIT_ERROR == null && !PacketAccessor.isLegacyVersion()) {
                if (PacketAccessor.isMojangMapped()) {
                    typeEnumChatFormat = PacketAccessor.TEAM_COLOR_ENUM;
                    RESET_COLOR = PacketAccessor.TEAM_RESET_COLOR;
                } else {
                    if (!PacketAccessor.isParamsVersion()) {
                        typeEnumChatFormat = (Class<? extends Enum>) Class.forName("net.minecraft.server." + PacketAccessor.VERSION + ".EnumChatFormat");
                    } else {
                        // 1.17+
                        typeEnumChatFormat = (Class<? extends Enum>) Class.forName("net.minecraft.EnumChatFormat");
                    }
                    RESET_COLOR = Enum.valueOf(typeEnumChatFormat, "RESET");
                }
                Class<?> typeCraftChatMessage = Class.forName(PacketAccessor.CRAFTBUKKIT_PACKAGE + ".util.CraftChatMessage");
                CraftChatMessage = typeCraftChatMessage.getMethod("fromString", String.class);
            }
        } catch (Throwable t) {
            if (PacketAccessor.INIT_ERROR == null) {
                PacketAccessor.INIT_ERROR = t.getClass().getSimpleName() + ": " + t.getMessage();
            }
            t.printStackTrace();
        }
    }

    public PacketWrapper(String name, int param, List<String> members) {
        if (param != 3 && param != 4) {
            throw new IllegalArgumentException("Method must be join or leave for player constructor");
        }
        this.param = param;
        if (PacketAccessor.INIT_ERROR != null) {
            this.error = PacketAccessor.INIT_ERROR;
            this.packet = null;
            this.packetParams = null;
            return;
        }
        if (PacketAccessor.isMojangMapped()) {
            this.packet = null;
            this.packetParams = null;
            buildMojangPlayerPackets(name, param, members);
        } else {
            this.packet = PacketAccessor.createPacket();
            this.packetParams = PacketAccessor.createPacketParams();
            setupDefaults(name, param);
            setupMembers(members);
        }
    }

    @SuppressWarnings("unchecked")
    public PacketWrapper(String name, String prefix, String suffix, int param, Collection<?> players, boolean visible) {
        this.param = param;
        if (PacketAccessor.INIT_ERROR != null) {
            this.error = PacketAccessor.INIT_ERROR;
            this.packet = null;
            this.packetParams = null;
            return;
        }
        if (PacketAccessor.isMojangMapped()) {
            this.packet = null;
            this.packetParams = null;
            buildMojangTeamPacket(name, prefix, suffix, param, players, visible);
            return;
        }

        this.packet = PacketAccessor.createPacket();
        this.packetParams = PacketAccessor.createPacketParams();
        setupDefaults(name, param);
        if (param == 0 || param == 2) {
            try {
                if (PacketAccessor.isLegacyVersion()) {
                    PacketAccessor.DISPLAY_NAME.set(packet, name);
                    PacketAccessor.PREFIX.set(packet, prefix);
                    PacketAccessor.SUFFIX.set(packet, suffix);
                } else {
                    String color = ChatColor.getLastColors(prefix);
                    String colorCode = null;
                    Enum<?> colorEnum = null;

                    if (!color.isEmpty()) {
                        colorCode = color.substring(color.length() - 1);
                        ChatColor byChar = ChatColor.getByChar(colorCode);
                        if (byChar != null) {
                            String chatColor = byChar.name();

                            if (chatColor.equalsIgnoreCase("MAGIC"))
                                chatColor = "OBFUSCATED";

                            colorEnum = Enum.valueOf(typeEnumChatFormat, chatColor);
                        } else {
                            colorCode = null;
                        }
                    }

                    if (colorCode != null) {
                        ChatColor byChar = ChatColor.getByChar(colorCode);
                        if (byChar != null) {
                            suffix = byChar + suffix;
                        }
                    }

                    if (!PacketAccessor.isParamsVersion()) {
                        PacketAccessor.TEAM_COLOR.set(packet, colorEnum == null ? RESET_COLOR : colorEnum);
                        PacketAccessor.DISPLAY_NAME.set(packet, toComponent(name));
                        PacketAccessor.PREFIX.set(packet, toComponent(prefix));
                        PacketAccessor.SUFFIX.set(packet, toComponent(suffix));
                    } else {
                        // 1.17+
                        PacketAccessor.TEAM_COLOR.set(packetParams, colorEnum == null ? RESET_COLOR : colorEnum);
                        PacketAccessor.DISPLAY_NAME.set(packetParams, toComponent(name));
                        PacketAccessor.PREFIX.set(packetParams, toComponent(prefix));
                        PacketAccessor.SUFFIX.set(packetParams, toComponent(suffix));
                    }
                }

                if (!PacketAccessor.isParamsVersion()) {
                    PacketAccessor.PACK_OPTION.set(packet, 1);

                    if (PacketAccessor.VISIBILITY != null) {
                        PacketAccessor.VISIBILITY.set(packet, visible ? "always" : "never");
                    }
                } else {
                    // 1.17+
                    PacketAccessor.PACK_OPTION.set(packetParams, 1);

                    if (PacketAccessor.VISIBILITY != null) {
                        PacketAccessor.VISIBILITY.set(packetParams, visible ? "always" : "never");
                    }
                }

                if (param == 0) {
                    ((Collection) PacketAccessor.MEMBERS.get(packet)).addAll(players);
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void buildMojangPlayerPackets(String name, int param, List<String> members) {
        if (members == null || members.isEmpty()) {
            return;
        }
        try {
            Object team = PacketAccessor.PLAYER_TEAM_CONSTRUCTOR.newInstance(PacketAccessor.EMPTY_SCOREBOARD, name);
            Object action = param == 3 ? PacketAccessor.ACTION_ADD : PacketAccessor.ACTION_REMOVE;
            for (String member : members) {
                if (member != null) {
                    mojangPackets.add(PacketAccessor.CREATE_PLAYER_PACKET.invoke(null, team, member, action));
                }
            }
        } catch (Throwable t) {
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    @SuppressWarnings("unchecked")
    private void buildMojangTeamPacket(String name, String prefix, String suffix, int param, Collection<?> players, boolean visible) {
        try {
            Object team = PacketAccessor.PLAYER_TEAM_CONSTRUCTOR.newInstance(PacketAccessor.EMPTY_SCOREBOARD, name);
            if (param == 1) {
                mojangPackets.add(PacketAccessor.CREATE_REMOVE_PACKET.invoke(null, team));
                return;
            }

            if (param == 0 || param == 2) {
                String safePrefix = prefix != null ? prefix : "";
                String safeSuffix = suffix != null ? suffix : "";
                String color = ChatColor.getLastColors(safePrefix);
                String colorCode = null;
                Enum<?> colorEnum = null;

                if (!color.isEmpty()) {
                    colorCode = color.substring(color.length() - 1);
                    ChatColor byChar = ChatColor.getByChar(colorCode);
                    if (byChar != null) {
                        String chatColor = byChar.name();
                        if (chatColor.equalsIgnoreCase("MAGIC")) {
                            chatColor = "OBFUSCATED";
                        }
                        colorEnum = Enum.valueOf(typeEnumChatFormat, chatColor);
                    } else {
                        colorCode = null;
                    }
                }

                if (colorCode != null) {
                    ChatColor byChar = ChatColor.getByChar(colorCode);
                    if (byChar != null) {
                        safeSuffix = byChar + safeSuffix;
                    }
                }

                PacketAccessor.TEAM_SET_DISPLAY_NAME.invoke(team, toComponent(name));
                PacketAccessor.TEAM_SET_PREFIX.invoke(team, toComponent(safePrefix));
                PacketAccessor.TEAM_SET_SUFFIX.invoke(team, toComponent(safeSuffix));
                PacketAccessor.TEAM_SET_COLOR.invoke(team, colorEnum == null ? RESET_COLOR : colorEnum);
                PacketAccessor.TEAM_SET_ALLOW_FRIENDLY_FIRE.invoke(team, true);
                PacketAccessor.TEAM_SET_SEE_FRIENDLY_INVISIBLES.invoke(team, false);
                PacketAccessor.TEAM_SET_NAMETAG_VISIBILITY.invoke(team, visible ? PacketAccessor.VISIBILITY_ALWAYS : PacketAccessor.VISIBILITY_NEVER);
                PacketAccessor.TEAM_SET_COLLISION_RULE.invoke(team, NametagHandler.DISABLE_PUSH_ALL_TAGS ? PacketAccessor.COLLISION_NEVER : PacketAccessor.COLLISION_ALWAYS);

                if (param == 0 && players != null && !players.isEmpty()) {
                    Collection<String> teamPlayers = (Collection<String>) PacketAccessor.TEAM_GET_PLAYERS.invoke(team);
                    for (Object member : players) {
                        if (member != null) {
                            teamPlayers.add(member.toString());
                        }
                    }
                }

                mojangPackets.add(PacketAccessor.CREATE_ADD_OR_MODIFY_PACKET.invoke(null, team, param == 0));
            }
        } catch (Throwable t) {
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private Object toComponent(String text) throws Exception {
        String safe = text != null ? text : "";
        Object components = CraftChatMessage.invoke(null, safe);
        if (components != null && Array.getLength(components) > 0) {
            Object first = Array.get(components, 0);
            if (first != null) {
                return first;
            }
        }
        if (PacketAccessor.COMPONENT_EMPTY != null) {
            return PacketAccessor.COMPONENT_EMPTY.invoke(null);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private void setupMembers(Collection<?> players) {
        try {
            players = players == null || players.isEmpty() ? new ArrayList<>() : players;
            ((Collection) PacketAccessor.MEMBERS.get(packet)).addAll(players);
        } catch (Exception e) {
            error = e.getMessage();
        }
    }

    private void setupDefaults(String name, int param) {
        try {
            PacketAccessor.TEAM_NAME.set(packet, name);
            PacketAccessor.PARAM_INT.set(packet, param);

            if (PacketAccessor.isParamsVersion()) {
                // 1.17+ These null values are not allowed, this initializes them.
                PacketAccessor.MEMBERS.set(packet, new ArrayList<>());
                PacketAccessor.PUSH.set(packetParams, "always");
                PacketAccessor.VISIBILITY.set(packetParams, "always");
                PacketAccessor.TEAM_COLOR.set(packetParams, RESET_COLOR);
            }
            if (NametagHandler.DISABLE_PUSH_ALL_TAGS && PacketAccessor.PUSH != null) {
                if (!PacketAccessor.isParamsVersion()) {
                    PacketAccessor.PUSH.set(packet, "never");
                } else {
                    // 1.17+
                    PacketAccessor.PUSH.set(packetParams, "never");
                }
            }
        } catch (Exception e) {
            error = e.getMessage();
        }
    }

    private void constructPacket() {
        try {
            if (!PacketAccessor.isMojangMapped() && PacketAccessor.isParamsVersion()) {
                // 1.17+ Spigot-mapped
                PacketAccessor.PARAMS.set(packet, (param == 0 || param == 2) ? Optional.ofNullable(packetParams) : Optional.empty());
            }
        } catch (Exception e) {
            error = e.getMessage();
        }
    }

    public void send() {
        send(Utils.getOnline());
    }

    public void send(Collection<? extends Player> players) {
        if (players == null || players.isEmpty()) {
            return;
        }
        if (PacketAccessor.isMojangMapped()) {
            for (Object mojangPacket : mojangPackets) {
                PacketAccessor.sendPacket(players, mojangPacket);
            }
            return;
        }
        constructPacket();
        PacketAccessor.sendPacket(players, packet);
    }

    public void send(Player player) {
        if (PacketAccessor.isMojangMapped()) {
            for (Object mojangPacket : mojangPackets) {
                PacketAccessor.sendPacket(player, mojangPacket);
            }
            return;
        }
        constructPacket();
        PacketAccessor.sendPacket(player, packet);
    }

}