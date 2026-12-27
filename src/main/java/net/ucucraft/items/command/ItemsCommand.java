package net.ucucraft.items.command;

import net.ucucraft.items.UcucraftItemsPlugin;
import net.ucucraft.items.api.ShimmerApi;
import net.ucucraft.items.config.Lang;
import net.ucucraft.items.item.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /items help|give|pack|shimmer-audit|reload */
public final class ItemsCommand implements CommandExecutor, TabCompleter {

    private static final String PERMISSION = "ucucraft.items.admin";
    private final UcucraftItemsPlugin plugin;

    public ItemsCommand(UcucraftItemsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        Lang lang = plugin.lang();
        if (!sender.hasPermission(PERMISSION)) {
            lang.send(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "help" -> help(sender);
            case "reload" -> {
                plugin.reloadEverything();
                lang.send(sender, "reloaded");
            }
            case "pack" -> generatePack(sender);
            case "give" -> give(sender, args);
            case "shimmer-audit" -> {
                try {
                    var file = plugin.shimmerService().audit();
                    lang.send(sender, "shimmer-audit-done", Map.of("path", file.getAbsolutePath()));
                } catch (java.io.IOException e) {
                    lang.send(sender, "pack-failed", Map.of("error", String.valueOf(e.getMessage())));
                }
            }
            case "springs" -> {
                var places = plugin.shimmerService().springs().places();
                if (places.isEmpty()) lang.send(sender, "springs-none");
                places.forEach((id, at) -> lang.send(sender, "springs-line", Map.of("id", id,
                        "x", String.valueOf(at.getBlockX()), "y", String.valueOf(at.getBlockY() + 1), "z", String.valueOf(at.getBlockZ()))));
            }
            default -> lang.send(sender, "usage");
        }
        return true;
    }

    private void help(CommandSender sender) {
        Lang lang = plugin.lang();
        lang.send(sender, "help-header");
        for (String sub : List.of("give", "pack", "shimmer-audit", "springs", "reload")) lang.sendPlain(sender, "help-" + sub);
    }

    private void give(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        ItemFactory items = plugin.items();
        if (args.length < 2) {
            lang.send(sender, "usage-give");
            return;
        }
        String id = args[1];
        if (!items.isKnown(id)) {
            lang.send(sender, "unknown-item", Map.of("id", id));
            return;
        }
        Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            lang.send(sender, args.length >= 3 ? "unknown-player" : "players-only",
                    Map.of("name", args.length >= 3 ? args[2] : ""));
            return;
        }
        int amount = args.length >= 4 ? parseInt(args[3], 1) : 1;
        ItemStack item = plugin.createItem(id);
        item.setAmount(amount);
        target.getInventory().addItem(item);

        // The item's own name (from item-names.<id>), so messages read "Storm Glass", not "storm_glass".
        var name = item.getItemMeta() != null && item.getItemMeta().hasItemName() ? item.getItemMeta().itemName() : null;
        String shown = name != null ? net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().serialize(name) : id;
        Map<String, String> placeholders = Map.of(
                "amount", String.valueOf(amount), "item", shown, "player", target.getName());
        lang.send(sender, "gave-item", placeholders);
        if (!target.equals(sender)) {
            lang.send(target, "received-item", placeholders);
        }
    }


    private void generatePack(CommandSender sender) {
        Lang lang = plugin.lang();
        lang.send(sender, "pack-generating");
        try {
            File zip = plugin.pack().generate();
            lang.send(sender, "pack-done", Map.of("path", zip.getAbsolutePath()));
            int sent = plugin.packHost().publish(zip);
            lang.send(sender, "pack-published", Map.of("count", String.valueOf(sent)));
        } catch (Exception e) {
            lang.send(sender, "pack-failed", Map.of("error", String.valueOf(e.getMessage())));
        }
    }

    private int parseInt(String value, int fallback) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(List.of("help", "give", "pack", "shimmer-audit", "springs", "reload"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            return filter(new ArrayList<>(plugin.items().ids()), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        return options.stream().filter(o -> o.toLowerCase().startsWith(lower)).toList();
    }
}
