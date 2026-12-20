package com.nametagedit.plugin.packets;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

class PacketAccessor {

    protected static final String CRAFTBUKKIT_PACKAGE = resolveCraftBukkitPackage();
    protected static final String VERSION = resolveVersionSegment(CRAFTBUKKIT_PACKAGE);
    protected static final int MAJOR_VERSION = VersionChecker.getMajorVersion();
    protected static final int MINOR_VERSION = resolveMinorVersion();

    private static final List<String> legacyVersions = Arrays.asList("v1_7_R1", "v1_7_R2", "v1_7_R3", "v1_7_R4", "v1_8_R1", "v1_8_R2", "v1_8_R3", "v1_9_R1", "v1_9_R2", "v1_10_R1", "v1_11_R1", "v1_12_R1");
    private static boolean CAULDRON_SERVER = false;
    private static boolean LEGACY_SERVER = false;
    private static boolean MOJANG_MAPPED = false;

    static String INIT_ERROR;

    private static Object UNSAFE;
    private static Method ALLOCATE_INSTANCE;

    // Spigot-mapped / legacy reflection fields
    static Field MEMBERS;
    static Field PREFIX;
    static Field SUFFIX;
    static Field TEAM_NAME;
    static Field PARAM_INT;
    static Field PACK_OPTION;
    static Field DISPLAY_NAME;
    static Field TEAM_COLOR;
    static Field PUSH;
    static Field VISIBILITY;
    // 1.17+ Spigot-mapped
    static Field PARAMS;

    // Mojang-mapped (Paper 1.20.5–1.21.11+, unobfuscated 26.x+) factory reflection
    static Object EMPTY_SCOREBOARD;
    static Constructor<?> PLAYER_TEAM_CONSTRUCTOR;
    static Method TEAM_SET_DISPLAY_NAME;
    static Method TEAM_SET_PREFIX;
    static Method TEAM_SET_SUFFIX;
    static Method TEAM_SET_COLOR;
    static Method TEAM_SET_ALLOW_FRIENDLY_FIRE;
    static Method TEAM_SET_SEE_FRIENDLY_INVISIBLES;
    static Method TEAM_SET_NAMETAG_VISIBILITY;
    static Method TEAM_SET_COLLISION_RULE;
    static Method TEAM_GET_PLAYERS;
    static Object VISIBILITY_ALWAYS;
    static Object VISIBILITY_NEVER;
    static Object COLLISION_ALWAYS;
    static Object COLLISION_NEVER;
    static Method CREATE_ADD_OR_MODIFY_PACKET;
    static Method CREATE_REMOVE_PACKET;
    static Method CREATE_PLAYER_PACKET;
    static Object ACTION_ADD;
    static Object ACTION_REMOVE;
    static Method COMPONENT_EMPTY;
    @SuppressWarnings("rawtypes")
    static Class<? extends Enum> TEAM_COLOR_ENUM;
    @SuppressWarnings("rawtypes")
    static Enum TEAM_RESET_COLOR;

    private static Method getHandle;
    private static Method sendPacket;
    private static Field playerConnection;

    private static Class<?> packetClass;
    // 1.17+ Spigot-mapped
    private static Class<?> packetParamsClass;

    static {
        try {
            Class.forName("cpw.mods.fml.common.Mod");
            CAULDRON_SERVER = true;
        } catch (ClassNotFoundException ignored) {
            // This is not a cauldron server
        }

        try {
            if (!VERSION.isEmpty() && legacyVersions.contains(VERSION)) {
                LEGACY_SERVER = true;
            }

            Class<?> typeCraftPlayer = Class.forName(CRAFTBUKKIT_PACKAGE + ".entity.CraftPlayer");
            getHandle = typeCraftPlayer.getMethod("getHandle");

            if (tryInitMojangMapped()) {
                MOJANG_MAPPED = true;
            } else {
                initSpigotMapped();
            }
        } catch (Throwable t) {
            INIT_ERROR = t.getClass().getSimpleName() + ": " + t.getMessage();
            t.printStackTrace();
        }
    }

    private static String resolveCraftBukkitPackage() {
        try {
            return Bukkit.getServer().getClass().getPackage().getName();
        } catch (Throwable ignored) {
            return "org.bukkit.craftbukkit";
        }
    }

    private static String resolveVersionSegment(String craftBukkitPkg) {
        String[] parts = craftBukkitPkg.split("\\.");
        if (parts.length > 3 && parts[3].startsWith("v")) {
            return parts[3];
        }
        return "";
    }

    private static int resolveMinorVersion() {
        if (!VERSION.isEmpty()) {
            String[] parts = VERSION.split("_");
            if (parts.length >= 2) {
                try {
                    return Integer.parseInt(parts[1]);
                } catch (NumberFormatException ignored) {
                    // Fall through to VersionChecker
                }
            }
        }
        return VersionChecker.getMinorVersion();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean tryInitMojangMapped() {
        Class<?> clientboundTeamPacket;
        try {
            clientboundTeamPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket");
        } catch (ClassNotFoundException ignored) {
            return false;
        }

        try {
            Class<?> typeNMSPlayer = Class.forName("net.minecraft.server.level.ServerPlayer");
            playerConnection = typeNMSPlayer.getField("connection");

            Class<?> typePacket = Class.forName("net.minecraft.network.protocol.Packet");
            sendPacket = findSendPacketMethod(playerConnection.getType(), typePacket, "send");

            Class<?> typeComponent = Class.forName("net.minecraft.network.chat.Component");
            try {
                COMPONENT_EMPTY = typeComponent.getMethod("empty");
            } catch (NoSuchMethodException ignored) {
                COMPONENT_EMPTY = null;
            }

            Class<?> typeScoreboard = Class.forName("net.minecraft.world.scores.Scoreboard");
            EMPTY_SCOREBOARD = typeScoreboard.getDeclaredConstructor().newInstance();

            Class<?> typePlayerTeam = Class.forName("net.minecraft.world.scores.PlayerTeam");
            PLAYER_TEAM_CONSTRUCTOR = typePlayerTeam.getConstructor(typeScoreboard, String.class);

            TEAM_SET_DISPLAY_NAME = typePlayerTeam.getMethod("setDisplayName", typeComponent);
            TEAM_SET_PREFIX = typePlayerTeam.getMethod("setPlayerPrefix", typeComponent);
            TEAM_SET_SUFFIX = typePlayerTeam.getMethod("setPlayerSuffix", typeComponent);
            TEAM_SET_ALLOW_FRIENDLY_FIRE = typePlayerTeam.getMethod("setAllowFriendlyFire", boolean.class);
            TEAM_SET_SEE_FRIENDLY_INVISIBLES = typePlayerTeam.getMethod("setSeeFriendlyInvisibles", boolean.class);
            TEAM_GET_PLAYERS = typePlayerTeam.getMethod("getPlayers");

            // Resolve color enum dynamically so ChatFormatting (<= 26.1) and TeamColor (26.2+) both work
            for (Method method : typePlayerTeam.getMethods()) {
                if (method.getName().equals("setColor") && method.getParameterCount() == 1 && method.getParameterTypes()[0].isEnum()) {
                    TEAM_SET_COLOR = method;
                    TEAM_COLOR_ENUM = (Class<? extends Enum>) method.getParameterTypes()[0];
                    TEAM_RESET_COLOR = Enum.valueOf(TEAM_COLOR_ENUM, "RESET");
                    break;
                }
            }
            if (TEAM_SET_COLOR == null) {
                throw new NoSuchMethodException("PlayerTeam#setColor");
            }

            Class<?> typeVisibility = Class.forName("net.minecraft.world.scores.Team$Visibility");
            TEAM_SET_NAMETAG_VISIBILITY = typePlayerTeam.getMethod("setNameTagVisibility", typeVisibility);
            VISIBILITY_ALWAYS = Enum.valueOf((Class<? extends Enum>) typeVisibility, "ALWAYS");
            VISIBILITY_NEVER = Enum.valueOf((Class<? extends Enum>) typeVisibility, "NEVER");

            Class<?> typeCollision = Class.forName("net.minecraft.world.scores.Team$CollisionRule");
            TEAM_SET_COLLISION_RULE = typePlayerTeam.getMethod("setCollisionRule", typeCollision);
            COLLISION_ALWAYS = Enum.valueOf((Class<? extends Enum>) typeCollision, "ALWAYS");
            COLLISION_NEVER = Enum.valueOf((Class<? extends Enum>) typeCollision, "NEVER");

            Class<?> typeAction = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket$Action");
            ACTION_ADD = Enum.valueOf((Class<? extends Enum>) typeAction, "ADD");
            ACTION_REMOVE = Enum.valueOf((Class<? extends Enum>) typeAction, "REMOVE");

            packetClass = clientboundTeamPacket;
            CREATE_ADD_OR_MODIFY_PACKET = clientboundTeamPacket.getMethod("createAddOrModifyPacket", typePlayerTeam, boolean.class);
            CREATE_REMOVE_PACKET = clientboundTeamPacket.getMethod("createRemovePacket", typePlayerTeam);
            CREATE_PLAYER_PACKET = clientboundTeamPacket.getMethod("createPlayerPacket", typePlayerTeam, String.class, typeAction);

            return true;
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to initialize Mojang-mapped team packets", t);
        }
    }

    private static void initSpigotMapped() throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field theUnsafeField = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafeField.setAccessible(true);
        UNSAFE = theUnsafeField.get(null);
        ALLOCATE_INSTANCE = UNSAFE.getClass().getMethod("allocateInstance", Class.class);

        if (CAULDRON_SERVER) {
            packetClass = Class.forName("net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardTeam");
            Class<?> typeNMSPlayer = Class.forName("net.minecraft.server.v1_7_R4.EntityPlayer");
            Class<?> typePlayerConnection = Class.forName("net.minecraft.server.v1_7_R4.PlayerConnection");
            playerConnection = typeNMSPlayer.getField("field_71135_a");
            sendPacket = typePlayerConnection.getMethod("func_147359_a", Class.forName("net.minecraft.server.v1_7_R4.Packet"));
        } else if (!isParamsVersion()) {
            packetClass = Class.forName("net.minecraft.server." + VERSION + ".PacketPlayOutScoreboardTeam");
            Class<?> typeNMSPlayer = Class.forName("net.minecraft.server." + VERSION + ".EntityPlayer");
            Class<?> typePlayerConnection = Class.forName("net.minecraft.server." + VERSION + ".PlayerConnection");
            playerConnection = typeNMSPlayer.getField("playerConnection");
            sendPacket = typePlayerConnection.getMethod("sendPacket", Class.forName("net.minecraft.server." + VERSION + ".Packet"));
        } else {
            // 1.17+ Spigot-mapped
            packetClass = Class.forName("net.minecraft.network.protocol.game.PacketPlayOutScoreboardTeam");
            packetParamsClass = Class.forName("net.minecraft.network.protocol.game.PacketPlayOutScoreboardTeam$b");
            Class<?> typeNMSPlayer = Class.forName("net.minecraft.server.level.EntityPlayer");
            Class<?> typePlayerConnection = Class.forName("net.minecraft.server.network.PlayerConnection");
            if (MAJOR_VERSION > 1 || MINOR_VERSION >= 20) {
                playerConnection = typeNMSPlayer.getField("c");
            } else {
                playerConnection = typeNMSPlayer.getField("b");
            }
            Class<?> typePacket = Class.forName("net.minecraft.network.protocol.Packet");
            sendPacket = findSendPacketMethod(typePlayerConnection, typePacket, "sendPacket");
        }

        PacketData currentVersion = null;
        for (PacketData packetData : PacketData.values()) {
            if (!VERSION.isEmpty() && VERSION.contains(packetData.name())) {
                currentVersion = packetData;
            }
        }

        if (currentVersion == null && (MAJOR_VERSION > 1 || MINOR_VERSION >= 21)) {
            currentVersion = PacketData.v1_21;
        }

        if (CAULDRON_SERVER) {
            currentVersion = PacketData.cauldron;
        }

        if (currentVersion != null) {
            if (!isParamsVersion()) {
                PREFIX = getNMS(currentVersion.getPrefix());
                SUFFIX = getNMS(currentVersion.getSuffix());
                MEMBERS = getNMS(currentVersion.getMembers());
                TEAM_NAME = getNMS(currentVersion.getTeamName());
                PARAM_INT = getNMS(currentVersion.getParamInt());
                PACK_OPTION = getNMS(currentVersion.getPackOption());
                DISPLAY_NAME = getNMS(currentVersion.getDisplayName());

                if (!isLegacyVersion()) {
                    TEAM_COLOR = getNMS(currentVersion.getColor());
                }

                if (isPushVersion()) {
                    PUSH = getNMS(currentVersion.getPush());
                }

                if (isVisibilityVersion()) {
                    VISIBILITY = getNMS(currentVersion.getVisibility());
                }
            } else {
                // 1.17+
                PARAM_INT = getNMS(currentVersion.getParamInt());
                TEAM_NAME = getNMS(currentVersion.getTeamName());
                MEMBERS = getNMS(currentVersion.getMembers());
                PARAMS = getNMS(currentVersion.getParams());

                PREFIX = getParamNMS(currentVersion.getPrefix());
                SUFFIX = getParamNMS(currentVersion.getSuffix());
                PACK_OPTION = getParamNMS(currentVersion.getPackOption());
                DISPLAY_NAME = getParamNMS(currentVersion.getDisplayName());
                TEAM_COLOR = getParamNMS(currentVersion.getColor());
                PUSH = getParamNMS(currentVersion.getPush());
                VISIBILITY = getParamNMS(currentVersion.getVisibility());
            }
        } else {
            throw new IllegalStateException("Unsupported server version: " + CRAFTBUKKIT_PACKAGE + " (" + Bukkit.getBukkitVersion() + ")");
        }
    }

    private static Method findSendPacketMethod(Class<?> connectionClass, Class<?> packetType, String preferredName) throws NoSuchMethodException {
        Class<?>[] expectedParams = new Class<?>[]{packetType};
        // First look for preferred name walking the hierarchy
        for (Class<?> cur = connectionClass; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getMethod(preferredName, expectedParams);
                return m;
            } catch (NoSuchMethodException ignored) {
                // Continue searching
            }
        }

        // Fall back to any single-(Packet) method, preferring superclass methods (1.20.2+)
        Class<?> superClass = connectionClass.getSuperclass();
        Stream<Method> methods = superClass != null
                ? Stream.concat(Arrays.stream(superClass.getMethods()), Arrays.stream(connectionClass.getMethods()))
                : Arrays.stream(connectionClass.getMethods());
        return methods
                .filter(method -> Arrays.equals(method.getParameterTypes(), expectedParams))
                .findFirst()
                .orElseThrow(() -> new NoSuchMethodException("No send(Packet) method found on " + connectionClass.getName()));
    }

    public static boolean isMojangMapped() {
        return MOJANG_MAPPED;
    }

    public static boolean isLegacyVersion() {
        return LEGACY_SERVER;
    }

    public static boolean isParamsVersion() {
        return MAJOR_VERSION > 1 || MINOR_VERSION >= 17;
    }

    private static boolean isPushVersion() {
        return MAJOR_VERSION > 1 || MINOR_VERSION >= 9;
    }

    private static boolean isVisibilityVersion() {
        return MAJOR_VERSION > 1 || MINOR_VERSION >= 8;
    }

    private static Field getNMS(String path) throws Exception {
        Field field = packetClass.getDeclaredField(path);
        field.setAccessible(true);
        return field;
    }

    // 1.17+
    private static Field getParamNMS(String path) throws Exception {
        Field field = packetParamsClass.getDeclaredField(path);
        field.setAccessible(true);
        return field;
    }

    static Object createPacket() {
        if (MOJANG_MAPPED) {
            return null;
        }
        try {
            if (!isParamsVersion()) {
                return packetClass.newInstance();
            } else {
                return ALLOCATE_INSTANCE.invoke(UNSAFE, packetClass);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    static Object createPacketParams() {
        if (MOJANG_MAPPED) {
            return null;
        }
        try {
            if (!isParamsVersion()) {
                return null;
            } else {
                return ALLOCATE_INSTANCE.invoke(UNSAFE, packetParamsClass);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    static void sendPacket(Collection<? extends Player> players, Object packet) {
        if (packet == null) return;
        for (Player player : players) {
            sendPacket(player, packet);
        }
    }

    static void sendPacket(Player player, Object packet) {
        if (player == null || packet == null) return;
        try {
            Object nmsPlayer = getHandle.invoke(player);
            if (nmsPlayer == null) return;
            Object connection = playerConnection.get(nmsPlayer);
            if (connection == null) return;
            sendPacket.invoke(connection, packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
