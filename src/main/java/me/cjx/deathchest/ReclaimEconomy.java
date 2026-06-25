package me.cjx.deathchest;

import java.math.BigDecimal;
import me.cjx.core.economy.CjxEconomyService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class ReclaimEconomy {
    private final DeathChestPlugin plugin;

    public ReclaimEconomy(DeathChestPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean charge(Player player, BigDecimal amount, String reason) {
        if (amount.signum() <= 0) {
            return true;
        }
        RegisteredServiceProvider<CjxEconomyService> registration =
                plugin.getServer().getServicesManager().getRegistration(CjxEconomyService.class);
        if (registration == null) {
            MessageUtil.warning(player, MessageUtil.warningText("Money service is not available."));
            return false;
        }
        CjxEconomyService economy = registration.getProvider();
        if (!economy.withdrawForPurchase(player.getUniqueId(), player.getName(), amount, reason)) {
            MessageUtil.warning(player, MessageUtil.warningText("You need ")
                    .append(MessageUtil.value(economy.format(amount)))
                    .append(MessageUtil.warningText(" for "))
                    .append(MessageUtil.value(reason))
                    .append(MessageUtil.warningText(".")));
            return false;
        }
        MessageUtil.success(player, MessageUtil.successText("Paid ")
                .append(MessageUtil.value(economy.format(amount)))
                .append(MessageUtil.successText(" for "))
                .append(MessageUtil.value(reason))
                .append(MessageUtil.successText(".")));
        return true;
    }

    public BigDecimal cost(String path) {
        String value = plugin.getConfig().getString(path, "0");
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            plugin.getLogger().warning("Invalid economy cost for " + path + ": " + value);
            return BigDecimal.ZERO;
        }
    }
}
