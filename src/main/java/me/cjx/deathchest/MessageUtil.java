package me.cjx.deathchest;

import me.cjx.core.CjxMessages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class MessageUtil {
    private MessageUtil() {
    }

    public static void info(CommandSender sender, Component message) {
        CjxMessages.info(sender, "Reclaim", message);
    }

    public static void success(CommandSender sender, Component message) {
        CjxMessages.success(sender, "Reclaim", message);
    }

    public static void warning(CommandSender sender, Component message) {
        CjxMessages.warning(sender, "Reclaim", message);
    }

    public static Component prefix() {
        return CjxMessages.prefix("Reclaim");
    }

    public static Component text(String text) {
        return CjxMessages.text(text);
    }

    public static Component white(String text) {
        return CjxMessages.white(text);
    }

    public static Component value(String text) {
        return CjxMessages.value(text);
    }

    public static Component successText(String text) {
        return CjxMessages.successText(text);
    }

    public static Component warningText(String text) {
        return CjxMessages.warningText(text);
    }

    public static Component label(String text) {
        return CjxMessages.label(text);
    }

    public static Component itemName(String text, NamedTextColor color) {
        return CjxMessages.itemName(text, color);
    }

    public static Component field(String label, String value) {
        return CjxMessages.field(label, value);
    }

    public static Component actionBarTracker(Player player, DeathChest deathChest) {
        Location chestLocation = deathChest.getPrimaryLocation();
        String chestName = "Lost Vault";
        if (chestLocation == null || chestLocation.getWorld() == null) {
            return warningText(chestName).append(text(" world is not loaded"));
        }

        if (!chestLocation.getWorld().equals(player.getWorld())) {
            return label(chestName)
                    .append(text(": "))
                    .append(value(chestLocation.getWorld().getName()))
                    .append(text(" "))
                    .append(value(formatBlockLocation(chestLocation)));
        }

        int distance = (int) Math.round(player.getLocation().distance(chestLocation));
        return label(chestName)
                .append(text(": "))
                .append(value(distance + " blocks"))
                .append(text(" away at "))
                .append(value(formatBlockLocation(chestLocation)));
    }

    public static Component expiryWarning(DeathChestPlugin plugin, DeathChest deathChest) {
        String remaining = formatRemainingTime(plugin, deathChest);
        if (remaining.equals("never")) {
            return text("No expiry configured.");
        }
        return text("Expires in ").append(value(remaining)).append(text("."));
    }

    public static String formatRemainingTime(DeathChestPlugin plugin, DeathChest deathChest) {
        long cleanupDays = plugin.getConfig().getLong("auto-cleanup-days", 7L);
        if (cleanupDays <= 0L) {
            return "never";
        }

        long defaultExpiresAt = deathChest.getCreationTime() + cleanupDays * 24L * 60L * 60L * 1000L;
        long expiresAt = deathChest.getExpiresAt() > 0L ? deathChest.getExpiresAt() : defaultExpiresAt;
        long remainingMillis = expiresAt - System.currentTimeMillis();
        if (remainingMillis <= 0L) {
            return "soon";
        }

        long totalMinutes = Math.max(1L, remainingMillis / 60_000L);
        long days = totalMinutes / (24L * 60L);
        long hours = (totalMinutes % (24L * 60L)) / 60L;
        long minutes = totalMinutes % 60L;

        if (days > 0L) {
            return days + "d " + hours + "h";
        }
        if (hours > 0L) {
            return hours + "h " + minutes + "m";
        }
        return minutes + "m";
    }

    public static String formatBlockLocation(Location location) {
        return location.getBlockX() + " " + location.getBlockY() + " " + location.getBlockZ();
    }
}
