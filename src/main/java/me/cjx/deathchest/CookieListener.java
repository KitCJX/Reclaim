package me.cjx.deathchest;

import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class CookieListener implements Listener {
    private final DeathChestPlugin plugin;

    public CookieListener(DeathChestPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onCookieUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.COOKIE || !item.hasItemMeta()) {
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer container = meta.getPersistentDataContainer();
        Integer storedExperience = container.get(plugin.getCookieExpKey(), PersistentDataType.INTEGER);
        String ownerText = container.get(plugin.getCookieOwnerKey(), PersistentDataType.STRING);
        if (storedExperience == null || ownerText == null) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        UUID ownerId;
        try {
            ownerId = UUID.fromString(ownerText);
        } catch (IllegalArgumentException exception) {
            MessageUtil.warning(player, MessageUtil.warningText("This experience cookie is invalid."));
            return;
        }

        if (!player.getUniqueId().equals(ownerId)) {
            MessageUtil.warning(player, MessageUtil.warningText("You cannot use another player's ")
                    .append(MessageUtil.value(plugin.getConfig().getString("cookie-name", "Cookie of Lost Knowledge")))
                    .append(MessageUtil.warningText(".")));
            return;
        }

        player.giveExp(Math.max(0, storedExperience));
        consumeOneCookie(player, event.getHand());
        MessageUtil.success(player, MessageUtil.successText("Restored ")
                .append(MessageUtil.value(String.valueOf(Math.max(0, storedExperience))))
                .append(MessageUtil.text(" experience.")));
    }

    private void consumeOneCookie(Player player, EquipmentSlot hand) {
        if (hand == EquipmentSlot.OFF_HAND) {
            ItemStack offhand = player.getInventory().getItemInOffHand();
            decrementOrClear(offhand);
            player.getInventory().setItemInOffHand(offhand == null || offhand.getAmount() <= 0 ? null : offhand);
            return;
        }

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        decrementOrClear(mainHand);
        player.getInventory().setItemInMainHand(mainHand == null || mainHand.getAmount() <= 0 ? null : mainHand);
    }

    private void decrementOrClear(ItemStack item) {
        if (item != null) {
            item.setAmount(item.getAmount() - 1);
        }
    }
}
