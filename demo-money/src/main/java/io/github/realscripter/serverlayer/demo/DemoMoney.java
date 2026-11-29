package io.github.realscripter.serverlayer.demo;

import io.github.realscripter.serverlayer.api.ServerLayerHud;
import io.github.realscripter.serverlayer.api.ServerLayerReadyEvent;
import java.text.NumberFormat;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class DemoMoney extends JavaPlugin implements Listener {
    private static final int OPENING_BALANCE = 100;
    private static final int COIN_VALUE = 25;
    private static final int SAVINGS_GOAL = 500;
    private static final int MAX_BALANCE = 1_000_000;
    private NamespacedKey balanceKey;
    private NamespacedKey coinKey;
    private ServerLayerHud hud;

    @Override public void onEnable() {
        balanceKey = new NamespacedKey(this, "balance");
        coinKey = new NamespacedKey(this, "demo_coin");
        hud = getServer().getServicesManager().load(ServerLayerHud.class);
        if (hud == null) throw new IllegalStateException("ServerLayer HUD service unavailable");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler public void onReady(ServerLayerReadyEvent event) { update(event.getPlayer()); }

    private int balance(Player player) {
        return player.getPersistentDataContainer().getOrDefault(balanceKey, PersistentDataType.INTEGER, OPENING_BALANCE);
    }

    private String label(Player player) {
        return "Saldo  $ " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("nl-NL")).format(balance(player));
    }

    private void update(Player player) {
        hud.show(player.getUniqueId(), label(player));
        int savings = Math.clamp(balance(player), 0, SAVINGS_GOAL);
        hud.showRow(player.getUniqueId(), 1, "Spaardoel  $" + savings + " / $" + SAVINGS_GOAL,
            savings * 1000 / SAVINGS_GOAL);
    }

    private void change(Player player, int amount) {
        player.getPersistentDataContainer().set(balanceKey, PersistentDataType.INTEGER, amount);
        update(player);
        player.sendMessage(Component.text(label(player), NamedTextColor.GREEN));
    }

    private ItemStack sample(Material material, String name, NamedTextColor color, boolean coin) {
        var stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(Component.text(name, color));
            if (coin) meta.getPersistentDataContainer().set(coinKey, PersistentDataType.BYTE, (byte) 1);
        });
        return stack;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Run this command in-game."); return true; }
        if (args.length == 0) {
            update(player);
            player.sendMessage(Component.text(label(player), NamedTextColor.GREEN));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("redeem")) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType() != Material.GOLD_NUGGET ||
                !hand.getItemMeta().getPersistentDataContainer().has(coinKey, PersistentDataType.BYTE)) {
                player.sendMessage("Houd een ServerLayer Munt in je hoofdhand.");
                return true;
            }
            int current = balance(player);
            if (current > MAX_BALANCE - COIN_VALUE) { player.sendMessage("Je saldo zit aan de limiet."); return true; }
            if (hand.getAmount() == 1) player.getInventory().setItemInMainHand(null);
            else hand.setAmount(hand.getAmount() - 1);
            change(player, current + COIN_VALUE);
            return true;
        }
        if (!player.hasPermission("serverlayer.demo.admin")) {
            player.sendMessage("Je hebt geen rechten voor dit testcommando.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("items")) {
            var leftovers = player.getInventory().addItem(
                sample(Material.GOLD_NUGGET, "ServerLayer Munt · $25", NamedTextColor.GOLD, true),
                sample(Material.PAPER, "ServerLayer Ticket", NamedTextColor.AQUA, false),
                sample(Material.AMETHYST_SHARD, "ServerLayer Kristal", NamedTextColor.LIGHT_PURPLE, false));
            if (!leftovers.isEmpty()) player.sendMessage("Je inventaris was te vol voor alle testitems.");
            return true;
        }
        if (args.length != 2 || !(args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("spend"))) return false;
        try {
            int delta = Integer.parseInt(args[1]);
            if (delta < 1 || delta > MAX_BALANCE) return false;
            int updated = balance(player) + (args[0].equalsIgnoreCase("add") ? delta : -delta);
            if (updated < 0 || updated > MAX_BALANCE) { player.sendMessage("Bedrag past niet binnen het saldo."); return true; }
            change(player, updated);
            return true;
        } catch (NumberFormatException invalid) { return false; }
    }
}
