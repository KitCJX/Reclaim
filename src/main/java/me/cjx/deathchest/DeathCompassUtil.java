package me.cjx.deathchest;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class DeathCompassUtil {
    private DeathCompassUtil() {
    }

    public static ItemStack createCompass(DeathChestPlugin plugin, DeathChest deathChest) {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta rawMeta = item.getItemMeta();
        if (!(rawMeta instanceof CompassMeta meta)) {
            return item;
        }

        String compassName = plugin.getConfig().getString("compass-name", "Compass of Return");
        meta.displayName(MessageUtil.itemName(compassName, NamedTextColor.AQUA));

        Location location = deathChest.getPrimaryLocation();
        if (location != null) {
            meta.setLodestone(location);
            meta.setLodestoneTracked(false);
        }

        PersistentDataContainer container = meta.getPersistentDataContainer();
        container.set(plugin.getCompassChestKey(), PersistentDataType.STRING, deathChest.getId().toString());
        container.set(plugin.getCompassWorldKey(), PersistentDataType.STRING,
                deathChest.getWorldId() == null ? "" : deathChest.getWorldId().toString());
        DeathChest.ChestBlock primary = deathChest.getBlocks().isEmpty() ? null : deathChest.getBlocks().get(0);
        if (primary != null) {
            container.set(plugin.getCompassXKey(), PersistentDataType.INTEGER, primary.x());
            container.set(plugin.getCompassYKey(), PersistentDataType.INTEGER, primary.y());
            container.set(plugin.getCompassZKey(), PersistentDataType.INTEGER, primary.z());
        }

        item.setItemMeta(meta);
        return item;
    }

    public static boolean giveCompassIfMissing(DeathChestPlugin plugin, Player player, DeathChest deathChest) {
        if (hasCompassForChest(plugin, player, deathChest.getId())) {
            return false;
        }

        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(createCompass(plugin, deathChest));
        Location dropLocation = player.getLocation();
        World world = dropLocation.getWorld();
        if (world != null) {
            for (ItemStack leftover : leftovers.values()) {
                world.dropItemNaturally(dropLocation, leftover);
            }
        }
        return true;
    }

    public static boolean hasCompassForChest(DeathChestPlugin plugin, Player player, UUID chestId) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isCompassForChest(plugin, item, chestId)) {
                return true;
            }
        }
        return false;
    }

    public static void removeCompass(DeathChestPlugin plugin, Player player, UUID chestId) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (isCompassForChest(plugin, contents[slot], chestId)) {
                contents[slot] = null;
            }
        }
        inventory.setContents(contents);
    }

    private static boolean isCompassForChest(DeathChestPlugin plugin, ItemStack item, UUID chestId) {
        return getCompassChestId(plugin, item)
                .map(chestId::equals)
                .orElse(false);
    }

    public static Optional<UUID> getCompassChestId(DeathChestPlugin plugin, ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }
        String storedId = meta.getPersistentDataContainer().get(plugin.getCompassChestKey(), PersistentDataType.STRING);
        if (storedId == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(storedId));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
