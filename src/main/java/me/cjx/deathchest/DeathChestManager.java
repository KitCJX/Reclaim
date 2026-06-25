package me.cjx.deathchest;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Nameable;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.TileState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class DeathChestManager {
    private final DeathChestPlugin plugin;
    private final File storageFile;
    private final Map<UUID, DeathChest> chestsById = new HashMap<>();
    private final Map<String, UUID> chestIdsByBlock = new HashMap<>();

    public DeathChestManager(DeathChestPlugin plugin) {
        this.plugin = plugin;
        this.storageFile = new File(plugin.getDataFolder(), "deathchests.yml");
    }

    public void loadDeathChests() {
        chestsById.clear();
        chestIdsByBlock.clear();

        FileConfiguration configuration = YamlConfiguration.loadConfiguration(storageFile);
        ConfigurationSection section = configuration.getConfigurationSection("chests");
        boolean changed = false;
        if (section == null) {
            return;
        }

        long cleanupMillis = plugin.getConfig().getLong("auto-cleanup-days", 7L) * 24L * 60L * 60L * 1000L;
        long now = System.currentTimeMillis();

        for (String key : section.getKeys(false)) {
            ConfigurationSection chestSection = section.getConfigurationSection(key);
            if (chestSection == null) {
                continue;
            }

            DeathChest deathChest = deserializeDeathChest(key, chestSection);
            if (deathChest == null) {
                changed = true;
                continue;
            }

            if (deathChest.isExpired(now, cleanupMillis)) {
                clearChestMetadata(deathChest);
                changed = true;
                continue;
            }

            if (!areChestBlocksPresent(deathChest)) {
                removeMarker(deathChest);
                changed = true;
                continue;
            }

            registerDeathChest(deathChest);
            tagChestBlocks(deathChest);
            spawnOrRefreshMarker(deathChest);
        }

        if (changed) {
            saveDeathChests();
        }
    }

    public void saveDeathChests() {
        FileConfiguration configuration = new YamlConfiguration();
        for (DeathChest deathChest : chestsById.values()) {
            String path = "chests." + deathChest.getId();
            configuration.set(path + ".owner", deathChest.getOwnerId().toString());
            configuration.set(path + ".owner-name", deathChest.getOwnerName());
            configuration.set(path + ".world", deathChest.getWorldName());
            configuration.set(path + ".world-id", deathChest.getWorldId() == null ? null : deathChest.getWorldId().toString());
            configuration.set(path + ".created-at", deathChest.getCreationTime());
            configuration.set(path + ".expires-at", deathChest.getExpiresAt());
            List<String> blocks = new ArrayList<>();
            for (DeathChest.ChestBlock block : deathChest.getBlocks()) {
                blocks.add(block.serialize());
            }
            configuration.set(path + ".blocks", blocks);
            DeathChest.ChestBlock primary = deathChest.getBlocks().isEmpty() ? null : deathChest.getBlocks().get(0);
            if (primary != null) {
                configuration.set(path + ".x", primary.x());
                configuration.set(path + ".y", primary.y());
                configuration.set(path + ".z", primary.z());
            }
        }

        try {
            configuration.save(storageFile);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save lost vault data: " + exception.getMessage());
        }
    }

    public DeathChest createDeathChest(Player owner, Location deathLocation, List<ItemStack> storedItems, int experience) {
        int radius = plugin.getConfig().getInt("search-radius", 6);
        Location primaryLocation = SafeLocationFinder.findSafeLocation(deathLocation, radius);
        if (primaryLocation == null) {
            return null;
        }

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : storedItems) {
            if (item != null && item.getType() != Material.AIR) {
                items.add(item.clone());
            }
        }

        UUID chestId = UUID.randomUUID();
        int storedExperience = Math.max(0, experience);
        if (storedExperience > 0) {
            items.add(createExperienceCookie(owner, chestId, storedExperience));
        }

        int requiredChests = Math.max(1, (int) Math.ceil(items.size() / 27.0D));
        List<Location> chestLocations = new ArrayList<>();
        chestLocations.add(primaryLocation);
        if (requiredChests > 1) {
            chestLocations.addAll(SafeLocationFinder.findAdditionalChestLocations(deathLocation, primaryLocation, radius,
                    requiredChests - 1));
        }
        if (chestLocations.size() < requiredChests) {
            return null;
        }

        List<Block> placedBlocks = new ArrayList<>();
        try {
            for (Location location : chestLocations) {
                Block block = location.getBlock();
                block.setType(Material.CHEST, false);
                placedBlocks.add(block);
            }

            List<Inventory> inventories = getBlockInventories(placedBlocks);
            if (!fillInventories(inventories, items)) {
                clearPlacedBlocks(placedBlocks, false);
                return null;
            }

            List<DeathChest.ChestBlock> blocks = new ArrayList<>();
            for (Location location : chestLocations) {
                blocks.add(DeathChest.ChestBlock.from(location));
            }
            DeathChest deathChest = new DeathChest(chestId, owner.getUniqueId(), owner.getName(),
                    deathLocation.getWorld() == null ? null : deathLocation.getWorld().getUID(),
                    deathLocation.getWorld() == null ? null : deathLocation.getWorld().getName(),
                    blocks, System.currentTimeMillis());

            tagChestBlocks(deathChest);

            if (!plugin.getConfig().getBoolean("allow-multiple-death-chests-per-player", false)) {
                for (DeathChest oldChest : new ArrayList<>(getDeathChestsForOwner(owner.getUniqueId()))) {
                    releaseDeathChest(oldChest);
                }
            }

            registerDeathChest(deathChest);
            spawnOrRefreshMarker(deathChest);
            saveDeathChests();
            return deathChest;
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Could not create lost vault: " + exception.getMessage());
            clearPlacedBlocks(placedBlocks, true);
            return null;
        }
    }

    public DeathChest getDeathChestAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        UUID id = chestIdsByBlock.get(blockKey(location.getWorld(), location.getBlockX(), location.getBlockY(),
                location.getBlockZ()));
        return id == null ? null : chestsById.get(id);
    }

    public DeathChest getDeathChest(UUID id) {
        return id == null ? null : chestsById.get(id);
    }

    public DeathChest getDeathChestByInventory(Inventory inventory) {
        if (inventory == null) {
            return null;
        }
        Location location = inventory.getLocation();
        DeathChest byLocation = getDeathChestAt(location);
        if (byLocation != null) {
            return byLocation;
        }

        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof Chest chest) {
            return getDeathChestAt(chest.getLocation());
        }
        if (holder instanceof DoubleChest doubleChest) {
            DeathChest left = getChestFromHolder(doubleChest.getLeftSide());
            return left != null ? left : getChestFromHolder(doubleChest.getRightSide());
        }
        return null;
    }

    public DeathChest getLatestDeathChest(UUID ownerId) {
        return getDeathChestsForOwner(ownerId).stream()
                .max(Comparator.comparingLong(DeathChest::getCreationTime))
                .orElse(null);
    }

    public List<DeathChest> getDeathChestsForOwner(UUID ownerId) {
        List<DeathChest> result = new ArrayList<>();
        for (DeathChest deathChest : chestsById.values()) {
            if (deathChest.getOwnerId().equals(ownerId)) {
                result.add(deathChest);
            }
        }
        result.sort(Comparator.comparingLong(DeathChest::getCreationTime).reversed());
        return result;
    }

    public List<DeathChest> findDeathChestsByOwnerName(String ownerName) {
        List<DeathChest> result = new ArrayList<>();
        if (ownerName == null) {
            return result;
        }
        for (DeathChest deathChest : chestsById.values()) {
            if (deathChest.getOwnerName().equalsIgnoreCase(ownerName)) {
                result.add(deathChest);
            }
        }
        result.sort(Comparator.comparingLong(DeathChest::getCreationTime).reversed());
        return result;
    }

    public Collection<DeathChest> getAllDeathChests() {
        return List.copyOf(chestsById.values());
    }

    public boolean isExpired(DeathChest deathChest) {
        long cleanupMillis = plugin.getConfig().getLong("auto-cleanup-days", 7L) * 24L * 60L * 60L * 1000L;
        return deathChest.isExpired(System.currentTimeMillis(), cleanupMillis);
    }

    public DeathChest extendExpiry(DeathChest deathChest, long extraMillis) {
        long cleanupMillis = plugin.getConfig().getLong("auto-cleanup-days", 7L) * 24L * 60L * 60L * 1000L;
        long defaultExpiresAt = cleanupMillis <= 0L ? 0L : deathChest.getCreationTime() + cleanupMillis;
        long currentExpiresAt = deathChest.getExpiresAt() > 0L ? deathChest.getExpiresAt() : defaultExpiresAt;
        long base = Math.max(System.currentTimeMillis(), currentExpiresAt);
        DeathChest updated = new DeathChest(deathChest.getId(), deathChest.getOwnerId(), deathChest.getOwnerName(),
                deathChest.getWorldId(), deathChest.getWorldName(), deathChest.getBlocks(), deathChest.getCreationTime(),
                base + extraMillis);
        unregisterDeathChest(deathChest);
        registerDeathChest(updated);
        saveDeathChests();
        return updated;
    }

    public boolean isChestEmpty(DeathChest deathChest) {
        Set<Inventory> visited = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Inventory inventory : getInventories(deathChest)) {
            if (!visited.add(inventory)) {
                continue;
            }
            for (ItemStack item : inventory.getContents()) {
                if (item != null && item.getType() != Material.AIR) {
                    return false;
                }
            }
        }
        return true;
    }

    public void claimDeathChest(DeathChest deathChest, Player actor) {
        if (!isChestEmpty(deathChest)) {
            return;
        }
        removeDeathChest(deathChest, true, false);
        Player owner = Bukkit.getPlayer(deathChest.getOwnerId());
        if (owner != null) {
            DeathCompassUtil.removeCompass(plugin, owner, deathChest.getId());
        }
        if (actor != null) {
            MessageUtil.success(actor, MessageUtil.successText("Lost vault claimed."));
        }
    }

    public void removeDeathChest(DeathChest deathChest, boolean removeBlocks, boolean dropContents) {
        unregisterDeathChest(deathChest);
        if (removeBlocks) {
            removeBlocks(deathChest, dropContents);
        } else {
            clearChestMetadata(deathChest);
        }
        saveDeathChests();
    }

    private ItemStack createExperienceCookie(Player owner, UUID chestId, int experience) {
        ItemStack item = new ItemStack(Material.COOKIE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String cookieName = plugin.getConfig().getString("cookie-name", "Cookie of Lost Knowledge");
            meta.displayName(MessageUtil.itemName(cookieName, NamedTextColor.GOLD));
            PersistentDataContainer container = meta.getPersistentDataContainer();
            container.set(plugin.getCookieExpKey(), PersistentDataType.INTEGER, experience);
            container.set(plugin.getCookieOwnerKey(), PersistentDataType.STRING, owner.getUniqueId().toString());
            container.set(plugin.getCookieChestKey(), PersistentDataType.STRING, chestId.toString());
            item.setItemMeta(meta);
        }
        return item;
    }

    private void registerDeathChest(DeathChest deathChest) {
        chestsById.put(deathChest.getId(), deathChest);
        World world = deathChest.getWorld();
        if (world == null) {
            return;
        }
        for (DeathChest.ChestBlock block : deathChest.getBlocks()) {
            chestIdsByBlock.put(blockKey(world, block.x(), block.y(), block.z()), deathChest.getId());
        }
    }

    private void unregisterDeathChest(DeathChest deathChest) {
        chestsById.remove(deathChest.getId());
        World world = deathChest.getWorld();
        if (world == null) {
            return;
        }
        for (DeathChest.ChestBlock block : deathChest.getBlocks()) {
            chestIdsByBlock.remove(blockKey(world, block.x(), block.y(), block.z()));
        }
    }

    private void releaseDeathChest(DeathChest deathChest) {
        unregisterDeathChest(deathChest);
        clearChestMetadata(deathChest);
    }

    private void tagChestBlocks(DeathChest deathChest) {
        World world = deathChest.getWorld();
        if (world == null) {
            return;
        }
        for (DeathChest.ChestBlock chestBlock : deathChest.getBlocks()) {
            Block block = chestBlock.toLocation(world).getBlock();
            BlockState state = block.getState();
            String title = plugin.getConfig().getString("chest-title", "Lost Vault");
            if (state instanceof Nameable nameable) {
                nameable.customName(MessageUtil.itemName(title, NamedTextColor.GOLD));
            }
            if (state instanceof TileState tileState) {
                PersistentDataContainer container = tileState.getPersistentDataContainer();
                container.set(plugin.getChestIdKey(), PersistentDataType.STRING, deathChest.getId().toString());
                container.set(plugin.getChestOwnerKey(), PersistentDataType.STRING, deathChest.getOwnerId().toString());
            }
            state.update(true, false);
        }
    }

    private void clearChestMetadata(DeathChest deathChest) {
        World world = deathChest.getWorld();
        if (world == null) {
            return;
        }
        removeMarker(deathChest);
        for (DeathChest.ChestBlock chestBlock : deathChest.getBlocks()) {
            Block block = chestBlock.toLocation(world).getBlock();
            if (block.getType() != Material.CHEST) {
                continue;
            }
            BlockState state = block.getState();
            if (state instanceof Nameable nameable) {
                nameable.customName(null);
            }
            if (state instanceof TileState tileState) {
                PersistentDataContainer container = tileState.getPersistentDataContainer();
                container.remove(plugin.getChestIdKey());
                container.remove(plugin.getChestOwnerKey());
            }
            state.update(true, false);
        }
    }

    private boolean areChestBlocksPresent(DeathChest deathChest) {
        World world = deathChest.getWorld();
        if (world == null) {
            return false;
        }
        for (DeathChest.ChestBlock block : deathChest.getBlocks()) {
            if (block.toLocation(world).getBlock().getType() != Material.CHEST) {
                return false;
            }
        }
        return true;
    }

    private DeathChest deserializeDeathChest(String idText, ConfigurationSection section) {
        try {
            UUID id = UUID.fromString(idText);
            UUID owner = UUID.fromString(section.getString("owner", ""));
            String ownerName = section.getString("owner-name", "Unknown");
            UUID worldId = null;
            String worldIdText = section.getString("world-id");
            if (worldIdText != null && !worldIdText.isBlank()) {
                worldId = UUID.fromString(worldIdText);
            }
            String worldName = section.getString("world");
            List<DeathChest.ChestBlock> blocks = new ArrayList<>();
            for (String value : section.getStringList("blocks")) {
                DeathChest.ChestBlock block = DeathChest.ChestBlock.parse(value);
                if (block != null) {
                    blocks.add(block);
                }
            }
            if (blocks.isEmpty() && section.isInt("x") && section.isInt("y") && section.isInt("z")) {
                blocks.add(new DeathChest.ChestBlock(section.getInt("x"), section.getInt("y"), section.getInt("z")));
            }
            if (blocks.isEmpty()) {
                return null;
            }
            return new DeathChest(id, owner, ownerName, worldId, worldName, blocks,
                    section.getLong("created-at", System.currentTimeMillis()), section.getLong("expires-at", 0L));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private List<Inventory> getInventories(DeathChest deathChest) {
        List<Inventory> inventories = new ArrayList<>();
        World world = deathChest.getWorld();
        if (world == null) {
            return inventories;
        }
        for (DeathChest.ChestBlock chestBlock : deathChest.getBlocks()) {
            BlockState state = chestBlock.toLocation(world).getBlock().getState();
            if (state instanceof Chest chest) {
                inventories.add(chest.getBlockInventory());
            } else if (state instanceof Container container) {
                inventories.add(container.getInventory());
            }
        }
        return inventories;
    }

    private List<Inventory> getBlockInventories(List<Block> blocks) {
        List<Inventory> inventories = new ArrayList<>();
        for (Block block : blocks) {
            BlockState state = block.getState();
            if (state instanceof Chest chest) {
                inventories.add(chest.getBlockInventory());
            } else if (state instanceof Container container) {
                inventories.add(container.getInventory());
            }
        }
        return inventories;
    }

    private boolean fillInventories(List<Inventory> inventories, List<ItemStack> items) {
        int itemIndex = 0;
        for (Inventory inventory : inventories) {
            for (int slot = 0; slot < inventory.getSize() && itemIndex < items.size(); slot++) {
                inventory.setItem(slot, items.get(itemIndex++));
            }
            if (itemIndex >= items.size()) {
                return true;
            }
        }
        return itemIndex >= items.size();
    }

    private void removeBlocks(DeathChest deathChest, boolean dropContents) {
        World world = deathChest.getWorld();
        if (world == null) {
            return;
        }
        removeMarker(deathChest);
        for (Inventory inventory : getInventories(deathChest)) {
            if (dropContents) {
                Location dropLocation = deathChest.getPrimaryLocation();
                if (dropLocation != null) {
                    for (ItemStack item : inventory.getContents()) {
                        if (item != null && item.getType() != Material.AIR) {
                            world.dropItemNaturally(dropLocation, item);
                        }
                    }
                }
            }
            inventory.clear();
        }
        for (DeathChest.ChestBlock chestBlock : deathChest.getBlocks()) {
            chestBlock.toLocation(world).getBlock().setType(Material.AIR, false);
        }
    }

    private void clearPlacedBlocks(List<Block> blocks, boolean dropContents) {
        for (Block block : blocks) {
            BlockState state = block.getState();
            if (dropContents && state instanceof Container container) {
                Location location = block.getLocation();
                World world = block.getWorld();
                for (ItemStack item : container.getInventory().getContents()) {
                    if (item != null && item.getType() != Material.AIR) {
                        world.dropItemNaturally(location, item);
                    }
                }
            }
            block.setType(Material.AIR, false);
        }
    }

    private DeathChest getChestFromHolder(InventoryHolder holder) {
        if (holder instanceof Chest chest) {
            return getDeathChestAt(chest.getLocation());
        }
        return null;
    }

    private void spawnOrRefreshMarker(DeathChest deathChest) {
        if (!plugin.getConfig().getBoolean("marker-enabled", true)) {
            removeMarker(deathChest);
            return;
        }

        Location primary = deathChest.getPrimaryLocation();
        if (primary == null || primary.getWorld() == null) {
            return;
        }

        removeMarker(deathChest);
        double height = plugin.getConfig().getDouble("marker-height", 1.35D);
        Location markerLocation = primary.clone().add(0.5D, height, 0.5D);
        String title = plugin.getConfig().getString("chest-title", "Lost Vault");
        primary.getWorld().spawn(markerLocation, TextDisplay.class, display -> {
            display.text(MessageUtil.value(deathChest.getOwnerName())
                    .append(MessageUtil.text("'s "))
                    .append(MessageUtil.itemName(title, NamedTextColor.GOLD)));
            display.setBillboard(Display.Billboard.CENTER);
            display.setShadowed(true);
            display.setPersistent(true);
            display.setGravity(false);
            display.setInvulnerable(true);
            display.getPersistentDataContainer().set(plugin.getMarkerChestKey(), PersistentDataType.STRING,
                    deathChest.getId().toString());
        });
    }

    private void removeMarker(DeathChest deathChest) {
        Location primary = deathChest.getPrimaryLocation();
        if (primary == null || primary.getWorld() == null) {
            return;
        }

        for (Entity entity : primary.getWorld().getNearbyEntities(primary, 8.0D, 8.0D, 8.0D,
                entity -> entity instanceof TextDisplay
                        && deathChest.getId().toString().equals(entity.getPersistentDataContainer()
                        .get(plugin.getMarkerChestKey(), PersistentDataType.STRING)))) {
            entity.remove();
        }
    }

    private String blockKey(World world, int x, int y, int z) {
        return world.getUID() + ":" + x + ":" + y + ":" + z;
    }
}
