package me.cjx.deathchest;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class DeathChestCommand implements CommandExecutor, TabCompleter {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z")
            .withZone(ZoneId.systemDefault());

    private final DeathChestPlugin plugin;

    public DeathChestCommand(DeathChestPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "locate" -> handleLocate(sender);
            case "compass" -> handleCompass(sender);
            case "list" -> handleList(sender, args);
            case "tp", "teleport" -> handleTeleport(sender, args);
            case "extend" -> handleExtend(sender, args);
            case "recover" -> handleRecover(sender, args);
            case "remove" -> handleRemove(sender, args);
            default -> sendUsage(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> values = new ArrayList<>();
            addIfStartsWith(values, "locate", args[0]);
                addIfStartsWith(values, "compass", args[0]);
                addIfStartsWith(values, "list", args[0]);
                addIfStartsWith(values, "tp", args[0]);
                addIfStartsWith(values, "teleport", args[0]);
                addIfStartsWith(values, "extend", args[0]);
                addIfStartsWith(values, "recover", args[0]);
            if (plugin.isAdmin(sender)) {
                addIfStartsWith(values, "remove", args[0]);
            }
            return values;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("list") && plugin.isAdmin(sender)) {
            List<String> values = new ArrayList<>();
            addIfStartsWith(values, "all", args[1]);
            for (DeathChest deathChest : plugin.getDeathChestManager().getAllDeathChests()) {
                addIfStartsWith(values, deathChest.getOwnerName(), args[1]);
            }
            return values;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("remove")
                || args[0].equalsIgnoreCase("tp")
                || args[0].equalsIgnoreCase("teleport")) && plugin.isAdmin(sender)) {
            List<String> names = new ArrayList<>();
            for (DeathChest deathChest : plugin.getDeathChestManager().getAllDeathChests()) {
                addIfStartsWith(names, deathChest.getOwnerName(), args[1]);
            }
            return names;
        }
        return List.of();
    }

    private void handleLocate(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }
        if (!plugin.hasLocatePermission(player)) {
            sendNoPermission(player);
            return;
        }

        DeathChest deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
        if (deathChest == null) {
            MessageUtil.warning(player, MessageUtil.warningText("You do not have an active lost vault."));
            return;
        }
        Location location = deathChest.getPrimaryLocation();
        if (location == null || location.getWorld() == null) {
            MessageUtil.warning(player, MessageUtil.warningText("Your lost vault world is not loaded."));
            return;
        }
        MessageUtil.info(player, MessageUtil.label("Latest Vault")
                .append(MessageUtil.text(": "))
                .append(MessageUtil.value(location.getWorld().getName()))
                .append(MessageUtil.text(" at "))
                .append(MessageUtil.value(MessageUtil.formatBlockLocation(location))));
        MessageUtil.info(player, MessageUtil.expiryWarning(plugin, deathChest));
    }

    private void handleCompass(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }
        if (!plugin.hasCompassPermission(player)) {
            sendNoPermission(player);
            return;
        }

        DeathChest deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
        if (deathChest == null) {
            MessageUtil.warning(player, MessageUtil.warningText("You do not have an active lost vault."));
            return;
        }
        if (DeathCompassUtil.hasCompassForChest(plugin, player, deathChest.getId())) {
            MessageUtil.info(player, MessageUtil.text("You already have a compass for that lost vault."));
            return;
        }
        BigDecimal cost = plugin.getReclaimEconomy().cost("economy.replacement-compass-cost");
        if (!plugin.getReclaimEconomy().charge(player, cost, "replacement compass")) {
            return;
        }
        DeathCompassUtil.giveCompassIfMissing(plugin, player, deathChest);
        MessageUtil.success(player, MessageUtil.successText("Compass of Return received."));
    }

    private void handleList(CommandSender sender, String[] args) {
        Collection<DeathChest> deathChests;
        if (plugin.isAdmin(sender) && args.length >= 2) {
            if (args[1].equalsIgnoreCase("all")) {
                deathChests = plugin.getDeathChestManager().getAllDeathChests();
            } else {
                deathChests = plugin.getDeathChestManager().findDeathChestsByOwnerName(args[1]);
            }
        } else if (sender instanceof Player player) {
            deathChests = plugin.getDeathChestManager().getDeathChestsForOwner(player.getUniqueId());
        } else if (plugin.isAdmin(sender)) {
            deathChests = plugin.getDeathChestManager().getAllDeathChests();
        } else {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }

        if (deathChests.isEmpty()) {
            MessageUtil.info(sender, MessageUtil.text("No active lost vaults."));
            return;
        }

        MessageUtil.info(sender, MessageUtil.label("Active Lost Vaults")
                .append(MessageUtil.text(": "))
                .append(MessageUtil.value(String.valueOf(deathChests.size()))));
        for (DeathChest deathChest : deathChests) {
            Location location = deathChest.getPrimaryLocation();
            String locationText = location == null || location.getWorld() == null
                    ? "world not loaded"
                    : location.getWorld().getName() + " " + MessageUtil.formatBlockLocation(location);
            MessageUtil.info(sender, MessageUtil.value(deathChest.getOwnerName())
                    .append(MessageUtil.text(" at "))
                    .append(MessageUtil.value(locationText))
                    .append(MessageUtil.text(" expires in "))
                    .append(MessageUtil.value(MessageUtil.formatRemainingTime(plugin, deathChest)))
                    .append(MessageUtil.text(" created "))
                    .append(MessageUtil.value(DATE_FORMAT.format(Instant.ofEpochMilli(deathChest.getCreationTime())))));
        }
    }

    private void handleTeleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }
        if (!plugin.hasTeleportPermission(player) && !plugin.isAdmin(sender)) {
            sendNoPermission(sender);
            return;
        }

        DeathChest deathChest;
        boolean selfTeleport = args.length < 2 || !plugin.isAdmin(sender);
        if (selfTeleport) {
            deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
        } else {
            deathChest = plugin.getDeathChestManager().findDeathChestsByOwnerName(args[1]).stream()
                    .findFirst()
                    .orElse(null);
        }
        if (deathChest == null) {
            MessageUtil.warning(sender, MessageUtil.warningText("No active lost vault found."));
            return;
        }

        Location location = deathChest.getPrimaryLocation();
        if (location == null || location.getWorld() == null) {
            MessageUtil.warning(sender, MessageUtil.warningText("That lost vault world is not loaded."));
            return;
        }
        if (selfTeleport) {
            BigDecimal cost = plugin.getReclaimEconomy().cost("economy.teleport-cost");
            if (!plugin.getReclaimEconomy().charge(player, cost, "lost vault teleport")) {
                return;
            }
        }

        player.teleport(location.clone().add(0.5D, 1.0D, 0.5D));
        MessageUtil.success(player, MessageUtil.successText("Teleported to ")
                .append(MessageUtil.value(deathChest.getOwnerName()))
                .append(MessageUtil.successText("'s lost vault.")));
    }

    private void handleExtend(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }
        if (!plugin.hasExtendPermission(player)) {
            sendNoPermission(sender);
            return;
        }
        DeathChest deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
        if (deathChest == null) {
            MessageUtil.warning(sender, MessageUtil.warningText("You do not have an active lost vault."));
            return;
        }
        if (plugin.getDeathChestManager().isExpired(deathChest)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Use ")
                    .append(MessageUtil.value("/reclaim recover"))
                    .append(MessageUtil.warningText(" for an expired lost vault.")));
            return;
        }
        int days = parseDays(args, "economy.default-extend-days");
        BigDecimal cost = plugin.getReclaimEconomy().cost("economy.extend-expiry-cost-per-day")
                .multiply(BigDecimal.valueOf(days));
        if (!plugin.getReclaimEconomy().charge(player, cost, "extend lost vault expiry")) {
            return;
        }
        DeathChest updated = plugin.getDeathChestManager().extendExpiry(deathChest, days * 24L * 60L * 60L * 1000L);
        MessageUtil.success(player, MessageUtil.successText("Extended lost vault expiry. "));
        MessageUtil.info(player, MessageUtil.expiryWarning(plugin, updated));
    }

    private void handleRecover(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.warning(sender, MessageUtil.warningText("Only players can use this command."));
            return;
        }
        if (!plugin.hasRecoverPermission(player)) {
            sendNoPermission(sender);
            return;
        }
        DeathChest deathChest = plugin.getDeathChestManager().getLatestDeathChest(player.getUniqueId());
        if (deathChest == null) {
            MessageUtil.warning(sender, MessageUtil.warningText("You do not have an active lost vault."));
            return;
        }
        if (!plugin.getDeathChestManager().isExpired(deathChest)) {
            MessageUtil.info(sender, MessageUtil.text("Your latest lost vault is not expired."));
            return;
        }
        int days = parseDays(args, "economy.default-recover-days");
        BigDecimal cost = plugin.getReclaimEconomy().cost("economy.recover-expired-cost");
        if (!plugin.getReclaimEconomy().charge(player, cost, "recover expired lost vault")) {
            return;
        }
        DeathChest updated = plugin.getDeathChestManager().extendExpiry(deathChest, days * 24L * 60L * 60L * 1000L);
        MessageUtil.success(player, MessageUtil.successText("Recovered expired lost vault. "));
        MessageUtil.info(player, MessageUtil.expiryWarning(plugin, updated));
    }

    private void handleRemove(CommandSender sender, String[] args) {
        if (!plugin.isAdmin(sender)) {
            sendNoPermission(sender);
            return;
        }
        if (args.length < 2) {
            MessageUtil.info(sender, MessageUtil.text("Usage: ")
                    .append(MessageUtil.value("/reclaim remove <player>")));
            return;
        }

        List<DeathChest> deathChests = plugin.getDeathChestManager().findDeathChestsByOwnerName(args[1]);
        if (deathChests.isEmpty()) {
            MessageUtil.warning(sender, MessageUtil.warningText("No active lost vault found for ")
                    .append(MessageUtil.value(args[1]))
                    .append(MessageUtil.warningText(".")));
            return;
        }
        for (DeathChest deathChest : deathChests) {
            plugin.getDeathChestManager().removeDeathChest(deathChest, true, true);
        }
        MessageUtil.success(sender, MessageUtil.successText("Removed ")
                .append(MessageUtil.value(String.valueOf(deathChests.size())))
                .append(MessageUtil.successText(" lost vault(s) for "))
                .append(MessageUtil.value(args[1]))
                .append(MessageUtil.successText(".")));
    }

    private void sendUsage(CommandSender sender) {
        MessageUtil.info(sender, MessageUtil.text("Usage: ")
                .append(MessageUtil.value("/reclaim <locate|compass|list|tp|extend|recover|remove>")));
    }

    private void sendNoPermission(CommandSender sender) {
        MessageUtil.warning(sender, MessageUtil.warningText("You do not have permission to use this command."));
    }

    private void addIfStartsWith(List<String> values, String value, String prefix) {
        if (value.toLowerCase().startsWith(prefix.toLowerCase()) && !values.contains(value)) {
            values.add(value);
        }
    }

    private int parseDays(String[] args, String configPath) {
        if (args.length >= 2) {
            try {
                return Math.max(1, Integer.parseInt(args[1]));
            } catch (NumberFormatException ignored) {
                return Math.max(1, plugin.getConfig().getInt(configPath, 1));
            }
        }
        return Math.max(1, plugin.getConfig().getInt(configPath, 1));
    }
}
