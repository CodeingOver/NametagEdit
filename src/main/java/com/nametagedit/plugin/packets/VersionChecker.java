/*
 * All rights by DomeDD (2018)
 * You are allowed to modify this code
 * You are allowed to use this code in your plugins for private projects
 * You are allowed to publish your plugin including this code as long as your plugin is for free and as long as you mention me (DomeDD)
 * You are NOT allowed to claim this plugin (BetterNick) as your own
 * You are NOT allowed to publish this plugin (BetterNick) or your modified version of this plugin (BetterNick)
 *
 */
package com.nametagedit.plugin.packets;

import org.bukkit.Bukkit;

public class VersionChecker {

    private static final int majorVersion;
    private static final int minorVersion;
    private static final int patchVersion;
    private static final BukkitVersion bukkitVersion;

    static {
        final String rawBukkitVersion = safeGetBukkitVersion();
        final int[] parsed = parseVersionNumbers(rawBukkitVersion);
        majorVersion = parsed[0];
        minorVersion = parsed[1];
        patchVersion = parsed[2];

        final String version = safeGetVersion();
        if (matches(version, "1.8") || matches(version, "1.8.1") || matches(version, "1.8.2"))
            bukkitVersion = BukkitVersion.v1_8_R1;
        else if (matches(version, "1.8.3"))
            bukkitVersion = BukkitVersion.v1_8_R2;
        else if (matches(version, "1.8.4") || matches(version, "1.8.5") || matches(version, "1.8.6") || matches(version, "1.8.7") || matches(version, "1.8.8") || matches(version, "1.8.9"))
            bukkitVersion = BukkitVersion.v1_8_R3;
        else if (matches(version, "1.9") || matches(version, "1.9.1") || matches(version, "1.9.2") || matches(version, "1.9.3"))
            bukkitVersion = BukkitVersion.v1_9_R1;
        else if (matches(version, "1.9.4"))
            bukkitVersion = BukkitVersion.v1_9_R2;
        else if (matches(version, "1.10") || matches(version, "1.10.1") || matches(version, "1.10.2"))
            bukkitVersion = BukkitVersion.v1_10_R1;
        else if (matches(version, "1.11") || matches(version, "1.11.1") || matches(version, "1.11.2"))
            bukkitVersion = BukkitVersion.v1_11_R1;
        else if (matches(version, "1.12") || matches(version, "1.12.1") || matches(version, "1.12.2"))
            bukkitVersion = BukkitVersion.v1_12_R1;
        else if (matches(version, "1.13"))
            bukkitVersion = BukkitVersion.v1_13_R1;
        else if (matches(version, "1.13.1") || matches(version, "1.13.2"))
            bukkitVersion = BukkitVersion.v1_13_R2;
        else if (matches(version, "1.14") || matches(version, "1.14.1") || matches(version, "1.14.2") || matches(version, "1.14.3"))
            bukkitVersion = BukkitVersion.v1_14_R1;
        else if (matches(version, "1.14.4"))
            bukkitVersion = BukkitVersion.v1_14_R2;
        else if (matches(version, "1.15") || matches(version, "1.15.1") || matches(version, "1.15.2"))
            bukkitVersion = BukkitVersion.v1_15_R1;
        else if (matches(version, "1.16.1"))
            bukkitVersion = BukkitVersion.v1_16_R1;
        else if (matches(version, "1.16.2") || matches(version, "1.16.3"))
            bukkitVersion = BukkitVersion.v1_16_R2;
        else if (matches(version, "1.16.4") || matches(version, "1.16.5"))
            bukkitVersion = BukkitVersion.v1_16_R3;
        else if (matches(version, "1.17") || matches(version, "1.17.1"))
            bukkitVersion = BukkitVersion.v1_17_R1;
        else if (matches(version, "1.18") || matches(version, "1.18.1") || matches(version, "1.18.2"))
            bukkitVersion = BukkitVersion.v1_18_R1;
        else if (matches(version, "1.19") || matches(version, "1.19.1") || matches(version, "1.19.2"))
            bukkitVersion = BukkitVersion.v1_19_R1;
        else if (matches(version, "1.19.3"))
            bukkitVersion = BukkitVersion.v1_19_R2;
        else if (matches(version, "1.19.4"))
            bukkitVersion = BukkitVersion.v1_19_R3;
        else if (matches(version, "1.20") || matches(version, "1.20.1"))
            bukkitVersion = BukkitVersion.v1_20_R1;
        else if (matches(version, "1.20.2"))
            bukkitVersion = BukkitVersion.v1_20_R2;
        else if (matches(version, "1.20.3") || matches(version, "1.20.4"))
            bukkitVersion = BukkitVersion.v1_20_R3;
        else if (matches(version, "1.20.5") || matches(version, "1.20.6"))
            bukkitVersion = BukkitVersion.v1_20_R4;
        else if (matches(version, "1.21") || matches(version, "1.21.1"))
            bukkitVersion = BukkitVersion.v1_21_R1;
        else if (matches(version, "1.21.2") || matches(version, "1.21.3"))
            bukkitVersion = BukkitVersion.v1_21_R2;
        else if (matches(version, "1.21.4"))
            bukkitVersion = BukkitVersion.v1_21_R3;
        else if (matches(version, "1.21.5"))
            bukkitVersion = BukkitVersion.v1_21_R4;
        else if (matches(version, "1.21.6") || matches(version, "1.21.7") || matches(version, "1.21.8"))
            bukkitVersion = BukkitVersion.v1_21_R5;
        else if (matches(version, "1.21.9") || matches(version, "1.21.10"))
            bukkitVersion = BukkitVersion.v1_21_R6;
        else if (matches(version, "1.21.11"))
            bukkitVersion = BukkitVersion.v1_21_R7;
        else if (majorVersion > 1 || minorVersion >= 21)
            bukkitVersion = BukkitVersion.MODERN;
        else
            bukkitVersion = null;
    }

    private static String safeGetBukkitVersion() {
        try {
            return Bukkit.getBukkitVersion();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String safeGetVersion() {
        try {
            return Bukkit.getVersion();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean matches(String version, String mcVersion) {
        return version.contains("(MC: " + mcVersion + ")")
                || safeGetBukkitVersion().split("-")[0].equals(mcVersion);
    }

    private static int[] parseVersionNumbers(String rawBukkitVersion) {
        int[] result = new int[]{1, 0, 0};
        if (rawBukkitVersion == null || rawBukkitVersion.isEmpty()) {
            return result;
        }
        String clean = rawBukkitVersion.split("-")[0];
        String[] split = clean.split("\\.");
        for (int i = 0; i < Math.min(3, split.length); i++) {
            try {
                result[i] = Integer.parseInt(split[i]);
            } catch (NumberFormatException ignored) {
                break;
            }
        }
        return result;
    }

    public static BukkitVersion getBukkitVersion() {
        return bukkitVersion;
    }

    public static int getMajorVersion() {
        return majorVersion;
    }

    public static int getMinorVersion() {
        return minorVersion;
    }

    public static int getPatchVersion() {
        return patchVersion;
    }

    public static boolean isAtLeast(int major, int minor, int patch) {
        if (majorVersion != major) return majorVersion > major;
        if (minorVersion != minor) return minorVersion > minor;
        return patchVersion >= patch;
    }

    public static boolean canHex() {
        return majorVersion > 1 || minorVersion >= 16;
    }

    public enum BukkitVersion {
        v1_8_R1, v1_8_R2, v1_8_R3, v1_9_R1, v1_9_R2, v1_10_R1, v1_11_R1, v1_12_R1, v1_13_R1, v1_13_R2, v1_14_R1, v1_14_R2, v1_15_R1, v1_16_R1, v1_16_R2, v1_16_R3, v1_17_R1, v1_18_R1, v1_19_R1, v1_19_R2, v1_19_R3, v1_20_R1, v1_20_R2, v1_20_R3, v1_20_R4, v1_21_R1, v1_21_R2, v1_21_R3, v1_21_R4, v1_21_R5, v1_21_R6, v1_21_R7, MODERN
    }

}
