package me.cjx.deathchest;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class SafeLocationFinder {
    private SafeLocationFinder() {
    }

    public static Location findSafeLocation(Location origin, int radius) {
        if (origin == null || origin.getWorld() == null) {
            return null;
        }

        World world = origin.getWorld();
        int baseX = origin.getBlockX();
        int baseY = clamp(origin.getBlockY(), world.getMinHeight() + 1, world.getMaxHeight() - 1);
        int baseZ = origin.getBlockZ();

        Location preferred = new Location(world, baseX, baseY, baseZ);
        if (isSafeChestLocation(preferred)) {
            return preferred;
        }

        for (int distance = 1; distance <= radius; distance++) {
            for (int yOffset = -distance; yOffset <= distance; yOffset++) {
                for (int xOffset = -distance; xOffset <= distance; xOffset++) {
                    for (int zOffset = -distance; zOffset <= distance; zOffset++) {
                        if (Math.max(Math.max(Math.abs(xOffset), Math.abs(yOffset)), Math.abs(zOffset)) != distance) {
                            continue;
                        }
                        Location candidate = new Location(world, baseX + xOffset, baseY + yOffset, baseZ + zOffset);
                        if (isSafeChestLocation(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }

        return findHighestSafeLocation(world, baseX, baseZ);
    }

    public static List<Location> findAdditionalChestLocations(Location origin, Location primary, int radius, int count) {
        List<Location> result = new ArrayList<>();
        if (origin == null || origin.getWorld() == null || primary == null || count <= 0) {
            return result;
        }

        World world = origin.getWorld();
        int baseX = primary.getBlockX();
        int baseY = primary.getBlockY();
        int baseZ = primary.getBlockZ();
        int[][] adjacentOffsets = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] offset : adjacentOffsets) {
            Location candidate = new Location(world, baseX + offset[0], baseY, baseZ + offset[1]);
            if (isSafeChestLocation(candidate) && !sameBlock(candidate, primary)) {
                result.add(candidate);
                if (result.size() >= count) {
                    return result;
                }
            }
        }

        for (int distance = 1; distance <= radius && result.size() < count; distance++) {
            for (int xOffset = -distance; xOffset <= distance && result.size() < count; xOffset++) {
                for (int zOffset = -distance; zOffset <= distance && result.size() < count; zOffset++) {
                    if (Math.max(Math.abs(xOffset), Math.abs(zOffset)) != distance) {
                        continue;
                    }
                    Location candidate = new Location(world, baseX + xOffset, baseY, baseZ + zOffset);
                    if (!sameBlock(candidate, primary) && !containsBlock(result, candidate) && isSafeChestLocation(candidate)) {
                        result.add(candidate);
                    }
                }
            }
        }
        return result;
    }

    public static boolean isSafeChestLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        World world = location.getWorld();
        int y = location.getBlockY();
        if (y <= world.getMinHeight() || y >= world.getMaxHeight()) {
            return false;
        }

        Block block = location.getBlock();
        Block below = block.getRelative(0, -1, 0);
        Material blockType = block.getType();
        Material belowType = below.getType();

        if (isDangerous(blockType) || isDangerous(belowType) || block.isLiquid() || below.isLiquid()) {
            return false;
        }
        if (blockType.isSolid()) {
            return false;
        }
        return belowType.isSolid();
    }

    private static Location findHighestSafeLocation(World world, int x, int z) {
        int highestY = world.getHighestBlockYAt(x, z) + 1;
        Location candidate = new Location(world, x, highestY, z);
        if (isSafeChestLocation(candidate)) {
            return candidate;
        }
        for (int y = Math.min(highestY, world.getMaxHeight() - 1); y > world.getMinHeight(); y--) {
            candidate = new Location(world, x, y, z);
            if (isSafeChestLocation(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isDangerous(Material material) {
        return material == Material.LAVA
                || material == Material.WATER
                || material == Material.FIRE
                || material == Material.SOUL_FIRE
                || material == Material.CACTUS
                || material == Material.MAGMA_BLOCK
                || material == Material.CAMPFIRE
                || material == Material.SOUL_CAMPFIRE;
    }

    private static boolean sameBlock(Location first, Location second) {
        return first.getWorld() != null
                && second.getWorld() != null
                && first.getWorld().getUID().equals(second.getWorld().getUID())
                && first.getBlockX() == second.getBlockX()
                && first.getBlockY() == second.getBlockY()
                && first.getBlockZ() == second.getBlockZ();
    }

    private static boolean containsBlock(List<Location> locations, Location candidate) {
        for (Location location : locations) {
            if (sameBlock(location, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
