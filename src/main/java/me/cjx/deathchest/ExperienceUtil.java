package me.cjx.deathchest;

import org.bukkit.entity.Player;

public final class ExperienceUtil {
    private ExperienceUtil() {
    }

    public static int getTotalExperience(Player player) {
        int apiTotal = Math.max(0, player.getTotalExperience());
        int calculatedTotal = getExperienceAtLevel(player.getLevel())
                + Math.round(player.getExp() * getExperienceToNextLevel(player.getLevel()));
        return Math.max(apiTotal, calculatedTotal);
    }

    public static void resetExperience(Player player) {
        player.setExp(0.0F);
        player.setLevel(0);
        player.setTotalExperience(0);
    }

    public static int getExperienceAtLevel(int level) {
        if (level <= 0) {
            return 0;
        }
        if (level <= 16) {
            return level * level + 6 * level;
        }
        if (level <= 31) {
            return (int) Math.floor(2.5D * level * level - 40.5D * level + 360.0D);
        }
        return (int) Math.floor(4.5D * level * level - 162.5D * level + 2220.0D);
    }

    public static int getExperienceToNextLevel(int level) {
        if (level >= 31) {
            return 9 * level - 158;
        }
        if (level >= 16) {
            return 5 * level - 38;
        }
        return 2 * level + 7;
    }
}
