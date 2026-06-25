package me.cjx.deathchest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public final class DeathChest {
    private final UUID id;
    private final UUID ownerId;
    private final String ownerName;
    private final UUID worldId;
    private final String worldName;
    private final List<ChestBlock> blocks;
    private final long creationTime;
    private final long expiresAt;

    public DeathChest(UUID id, UUID ownerId, String ownerName, UUID worldId, String worldName,
                      List<ChestBlock> blocks, long creationTime) {
        this(id, ownerId, ownerName, worldId, worldName, blocks, creationTime, 0L);
    }

    public DeathChest(UUID id, UUID ownerId, String ownerName, UUID worldId, String worldName,
                      List<ChestBlock> blocks, long creationTime, long expiresAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.ownerName = ownerName == null ? "Unknown" : ownerName;
        this.worldId = worldId;
        this.worldName = worldName;
        this.blocks = Collections.unmodifiableList(new ArrayList<>(blocks));
        this.creationTime = creationTime;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public UUID getWorldId() {
        return worldId;
    }

    public String getWorldName() {
        return worldName;
    }

    public List<ChestBlock> getBlocks() {
        return blocks;
    }

    public long getCreationTime() {
        return creationTime;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public boolean isExpired(long now, long fallbackCleanupMillis) {
        if (fallbackCleanupMillis <= 0L) {
            return false;
        }
        long effectiveExpiresAt = expiresAt > 0L ? expiresAt : creationTime + fallbackCleanupMillis;
        return now > effectiveExpiresAt;
    }

    public World getWorld() {
        World byId = worldId == null ? null : Bukkit.getWorld(worldId);
        if (byId != null) {
            return byId;
        }
        return worldName == null ? null : Bukkit.getWorld(worldName);
    }

    public Location getPrimaryLocation() {
        World world = getWorld();
        if (world == null || blocks.isEmpty()) {
            return null;
        }
        return blocks.get(0).toLocation(world);
    }

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        World world = getWorld();
        if (world == null || !world.getUID().equals(location.getWorld().getUID())) {
            return false;
        }
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        for (ChestBlock block : blocks) {
            if (block.x() == x && block.y() == y && block.z() == z) {
                return true;
            }
        }
        return false;
    }

    public record ChestBlock(int x, int y, int z) {
        public Location toLocation(World world) {
            return new Location(world, x, y, z);
        }

        public static ChestBlock from(Location location) {
            return new ChestBlock(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        }

        public String serialize() {
            return x + "," + y + "," + z;
        }

        public static ChestBlock parse(String value) {
            if (value == null) {
                return null;
            }
            String[] parts = value.split(",");
            if (parts.length != 3) {
                return null;
            }
            try {
                return new ChestBlock(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                        Integer.parseInt(parts[2].trim()));
            } catch (NumberFormatException exception) {
                return null;
            }
        }
    }
}
