package me.cjx.deathchest;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class DeathChestListener implements Listener {
    private final DeathChestPlugin plugin;

    public DeathChestListener(DeathChestPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!plugin.hasUsePermission(player)) {
            return;
        }

        List<ItemStack> items = collectInventoryItems(player.getInventory());
        int experience = ExperienceUtil.getTotalExperience(player);
        Location deathLocation = player.getLocation();
        DeathChest deathChest = plugin.getDeathChestManager().createDeathChest(player, deathLocation, items, experience);
        if (deathChest == null) {
            MessageUtil.warning(player, MessageUtil.warningText("Could not create a safe lost vault. ")
                    .append(MessageUtil.text("Your normal death drops were left unchanged.")));
            return;
        }

        event.getDrops().clear();
        event.setDroppedExp(0);
        clearPlayerInventory(player.getInventory());
        ExperienceUtil.resetExperience(player);
        MessageUtil.success(player, MessageUtil.successText("Stored ")
                .append(MessageUtil.text(experience > 0 ? "your items and experience in a " : "your items in a "))
                .append(MessageUtil.value(plugin.getConfig().getString("chest-title", "Lost Vault")))
                .append(MessageUtil.text(".")));
        MessageUtil.info(player, MessageUtil.expiryWarning(plugin, deathChest));
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            DeathChest deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
            if (deathChest != null && plugin.hasUsePermission(player)) {
                DeathCompassUtil.giveCompassIfMissing(plugin, player, deathChest);
                MessageUtil.info(player, MessageUtil.expiryWarning(plugin, deathChest));
            }
        }, 1L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        DeathChest deathChest = plugin.getDeathChestManager().getDeathChestByInventory(event.getInventory());
        if (deathChest == null || !(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (deathChest.getOwnerId().equals(player.getUniqueId()) || plugin.canAdminOpen(player)) {
            return;
        }
        event.setCancelled(true);
        MessageUtil.warning(player, MessageUtil.text("This lost vault belongs to ")
                .append(MessageUtil.value(deathChest.getOwnerName()))
                .append(MessageUtil.text(".")));
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        DeathChest deathChest = plugin.getDeathChestManager().getDeathChestByInventory(event.getInventory());
        if (deathChest == null || !(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (!deathChest.getOwnerId().equals(player.getUniqueId()) && !plugin.canAdminOpen(player)) {
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> plugin.getDeathChestManager().claimDeathChest(deathChest, player));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        DeathChest deathChest = plugin.getDeathChestManager().getDeathChestAt(event.getBlock().getLocation());
        if (deathChest == null) {
            return;
        }
        if (plugin.canAdminOpen(event.getPlayer())) {
            event.setCancelled(true);
            plugin.getDeathChestManager().removeDeathChest(deathChest, true, true);
            MessageUtil.success(event.getPlayer(), MessageUtil.successText("Lost vault removed."));
            return;
        }
        event.setCancelled(true);
        MessageUtil.warning(event.getPlayer(), MessageUtil.warningText("Lost vaults cannot be broken ")
                .append(MessageUtil.text("until claimed.")));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        removeProtectedBlocks(event.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        removeProtectedBlocks(event.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (plugin.getDeathChestManager().getDeathChestAt(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (containsProtectedBlock(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (containsProtectedBlock(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (plugin.getDeathChestManager().getDeathChestByInventory(event.getSource()) != null
                || plugin.getDeathChestManager().getDeathChestByInventory(event.getDestination()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryPickupItem(InventoryPickupItemEvent event) {
        if (plugin.getDeathChestManager().getDeathChestByInventory(event.getInventory()) != null) {
            event.setCancelled(true);
        }
    }

    private List<ItemStack> collectInventoryItems(PlayerInventory inventory) {
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack item : inventory.getStorageContents()) {
            addIfPresent(result, item);
        }
        for (ItemStack item : inventory.getArmorContents()) {
            addIfPresent(result, item);
        }
        addIfPresent(result, inventory.getItemInOffHand());
        return result;
    }

    private void addIfPresent(List<ItemStack> items, ItemStack item) {
        if (item != null && item.getType() != Material.AIR) {
            items.add(item.clone());
        }
    }

    private void clearPlayerInventory(PlayerInventory inventory) {
        inventory.setStorageContents(new ItemStack[inventory.getStorageContents().length]);
        inventory.setArmorContents(new ItemStack[inventory.getArmorContents().length]);
        inventory.setItemInOffHand(null);
    }

    private void removeProtectedBlocks(List<Block> blocks) {
        Iterator<Block> iterator = blocks.iterator();
        while (iterator.hasNext()) {
            if (plugin.getDeathChestManager().getDeathChestAt(iterator.next().getLocation()) != null) {
                iterator.remove();
            }
        }
    }

    private boolean containsProtectedBlock(List<Block> blocks) {
        for (Block block : blocks) {
            if (plugin.getDeathChestManager().getDeathChestAt(block.getLocation()) != null) {
                return true;
            }
        }
        return false;
    }
}
