package me.cjx.deathchest;

import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.UUID;

public final class DeathChestPlugin extends JavaPlugin {
    private NamespacedKey chestIdKey;
    private NamespacedKey chestOwnerKey;
    private NamespacedKey cookieExpKey;
    private NamespacedKey cookieOwnerKey;
    private NamespacedKey cookieChestKey;
    private NamespacedKey compassChestKey;
    private NamespacedKey compassWorldKey;
    private NamespacedKey compassXKey;
    private NamespacedKey compassYKey;
    private NamespacedKey compassZKey;
    private NamespacedKey markerChestKey;

    private DeathChestManager deathChestManager;
    private ReclaimEconomy reclaimEconomy;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        chestIdKey = new NamespacedKey(this, "death_chest_id");
        chestOwnerKey = new NamespacedKey(this, "death_chest_owner");
        cookieExpKey = new NamespacedKey(this, "cookie_exp");
        cookieOwnerKey = new NamespacedKey(this, "cookie_owner");
        cookieChestKey = new NamespacedKey(this, "cookie_chest_id");
        compassChestKey = new NamespacedKey(this, "compass_chest_id");
        compassWorldKey = new NamespacedKey(this, "compass_world");
        compassXKey = new NamespacedKey(this, "compass_x");
        compassYKey = new NamespacedKey(this, "compass_y");
        compassZKey = new NamespacedKey(this, "compass_z");
        markerChestKey = new NamespacedKey(this, "marker_chest_id");

        deathChestManager = new DeathChestManager(this);
        reclaimEconomy = new ReclaimEconomy(this);
        deathChestManager.loadDeathChests();
        startCompassTracker();

        getServer().getPluginManager().registerEvents(new DeathChestListener(this), this);
        getServer().getPluginManager().registerEvents(new CookieListener(this), this);

        DeathChestCommand commandExecutor = new DeathChestCommand(this);
        PluginCommand command = getCommand("reclaim");
        if (command != null) {
            command.setExecutor(commandExecutor);
            command.setTabCompleter(commandExecutor);
        }
    }

    @Override
    public void onDisable() {
        if (deathChestManager != null) {
            deathChestManager.saveDeathChests();
        }
    }

    public DeathChestManager getDeathChestManager() {
        return deathChestManager;
    }

    public ReclaimEconomy getReclaimEconomy() {
        return reclaimEconomy;
    }

    public NamespacedKey getChestIdKey() {
        return chestIdKey;
    }

    public NamespacedKey getChestOwnerKey() {
        return chestOwnerKey;
    }

    public NamespacedKey getCookieExpKey() {
        return cookieExpKey;
    }

    public NamespacedKey getCookieOwnerKey() {
        return cookieOwnerKey;
    }

    public NamespacedKey getCookieChestKey() {
        return cookieChestKey;
    }

    public NamespacedKey getCompassChestKey() {
        return compassChestKey;
    }

    public NamespacedKey getCompassWorldKey() {
        return compassWorldKey;
    }

    public NamespacedKey getCompassXKey() {
        return compassXKey;
    }

    public NamespacedKey getCompassYKey() {
        return compassYKey;
    }

    public NamespacedKey getCompassZKey() {
        return compassZKey;
    }

    public NamespacedKey getMarkerChestKey() {
        return markerChestKey;
    }

    public boolean isAdmin(org.bukkit.command.CommandSender sender) {
        return sender.hasPermission("reclaim.admin")
                || sender.hasPermission("deathchest.admin")
                || sender.hasPermission("deathchestxp.admin");
    }

    public boolean canAdminOpen(org.bukkit.command.CommandSender sender) {
        return getConfig().getBoolean("admin-can-open", true) && isAdmin(sender);
    }

    public boolean hasUsePermission(Player player) {
        return player.hasPermission("reclaim.use") || player.hasPermission("deathchest.use");
    }

    public boolean hasLocatePermission(Player player) {
        return player.hasPermission("reclaim.command.locate") || player.hasPermission("deathchest.command.locate");
    }

    public boolean hasCompassPermission(Player player) {
        return player.hasPermission("reclaim.command.compass") || player.hasPermission("deathchest.command.compass");
    }

    public boolean hasTeleportPermission(Player player) {
        return player.hasPermission("reclaim.command.teleport");
    }

    public boolean hasExtendPermission(Player player) {
        return player.hasPermission("reclaim.command.extend");
    }

    public boolean hasRecoverPermission(Player player) {
        return player.hasPermission("reclaim.command.recover");
    }

    private void startCompassTracker() {
        if (!getConfig().getBoolean("actionbar-tracker-enabled", true)) {
            return;
        }

        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player player : getServer().getOnlinePlayers()) {
                UUID chestId = getHeldCompassChestId(player);
                if (chestId == null) {
                    continue;
                }
                DeathChest deathChest = deathChestManager.getDeathChest(chestId);
                if (deathChest == null || !deathChest.getOwnerId().equals(player.getUniqueId())) {
                    continue;
                }
                player.sendActionBar(MessageUtil.actionBarTracker(player, deathChest));
            }
        }, 20L, 20L);
    }

    private UUID getHeldCompassChestId(Player player) {
        UUID mainHand = getCompassChestId(player.getInventory().getItemInMainHand());
        if (mainHand != null) {
            return mainHand;
        }
        return getCompassChestId(player.getInventory().getItemInOffHand());
    }

    private UUID getCompassChestId(ItemStack item) {
        return DeathCompassUtil.getCompassChestId(this, item).orElse(null);
    }
}
