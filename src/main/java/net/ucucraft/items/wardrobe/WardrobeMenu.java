package net.ucucraft.items.wardrobe;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.ucucraft.items.config.Lang;
import net.ucucraft.items.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/**
 * /wardrobe [preview]: both slots with the piece worn in each, a show/hide switch for each, and a preview. Click a worn
 * piece to take it off, click a cosmetic in your own inventory to wear it. The preview is a Mannequin with your
 * skin and your look, which only you can see, because the game draws your own player from your real armor.
 */
public final class WardrobeMenu implements Listener, CommandExecutor {

    private static final int HEAD = 11, HEAD_TOGGLE = 20, CHEST = 15, CHEST_TOGGLE = 24, PREVIEW = 13;
    private static final int PREVIEW_TICKS = 160;

    private final Plugin plugin;
    private final Wardrobe wardrobe;
    private final Lang lang;

    public WardrobeMenu(Plugin plugin, Wardrobe wardrobe, Lang lang) {
        this.plugin = plugin;
        this.wardrobe = wardrobe;
        this.lang = lang;
    }

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            lang.send(sender, "players-only");
            return true;
        }
        if (!player.hasPermission("ucucraft.items.use")) {
            lang.send(player, "no-permission");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("preview")) preview(player);
        else open(player);
        return true;
    }

    public void open(Player player) {
        Holder holder = new Holder();
        holder.inventory = Bukkit.createInventory(holder, 36, Text.parse(lang.raw("wardrobe-title")));
        draw(player, holder.inventory);
        player.openInventory(holder.inventory);
    }

    private void draw(Player player, Inventory inv) {
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
        slot(player, inv, EquipmentSlot.HEAD, HEAD, HEAD_TOGGLE, "wardrobe-head");
        slot(player, inv, EquipmentSlot.CHEST, CHEST, CHEST_TOGGLE, "wardrobe-chest");
        inv.setItem(PREVIEW, button(Material.ARMOR_STAND, lang.raw("wardrobe-preview"), lang.rawList("wardrobe-preview-lore")));
        inv.setItem(31, button(Material.BOOK, lang.raw("wardrobe-help"), lang.rawList("wardrobe-help-lore")));
    }

    private void slot(Player player, Inventory inv, EquipmentSlot slot, int at, int toggle, String title) {
        ItemStack piece = wardrobe.worn(player, slot);
        if (piece == null) {
            inv.setItem(at, button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, lang.raw(title), lang.rawList("wardrobe-empty")));
        } else {
            ItemStack shown = piece.clone();
            var meta = shown.getItemMeta();
            var lore = new java.util.ArrayList<>(List.of(Text.parse(lang.raw(title))));
            lang.rawList("wardrobe-take-off").forEach(line -> lore.add(Text.parse(line)));
            meta.lore(lore);
            shown.setItemMeta(meta);
            inv.setItem(at, shown);
        }
        boolean hidden = wardrobe.hidden(player, slot);
        inv.setItem(toggle, button(hidden ? Material.GRAY_DYE : Material.LIME_DYE,
                lang.raw(hidden ? "wardrobe-hidden" : "wardrobe-shown"),
                lang.rawList(hidden ? "wardrobe-hidden-lore" : "wardrobe-shown-lore")));
    }

    private static ItemStack button(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.itemName(Text.parse(name == null ? "" : name));
        meta.lore(lore.stream().map(Text::parse).toList());
        meta.setHideTooltip(name == null || name.isBlank());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        event.setCancelled(true);
        Inventory top = event.getView().getTopInventory();
        if (event.getClickedInventory() != top) {
            // A cosmetic clicked in the player's own inventory is worn.
            ItemStack clicked = event.getCurrentItem();
            Cosmetic c = wardrobe.cosmetic(clicked);
            if (c != null && wardrobe.allowed(player, c)) {
                ItemStack old = wardrobe.wear(player, clicked);
                event.setCurrentItem(clicked.getAmount() > 0 ? clicked : null);
                wardrobe.give(player, old);
                draw(player, top);
            }
            return;
        }
        switch (event.getRawSlot()) {
            case HEAD, CHEST -> {
                EquipmentSlot slot = event.getRawSlot() == HEAD ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;
                ItemStack old = wardrobe.takeOff(player, slot);
                if (old != null) {
                    wardrobe.give(player, old);
                    draw(player, top);
                }
            }
            case HEAD_TOGGLE, CHEST_TOGGLE -> {
                EquipmentSlot slot = event.getRawSlot() == HEAD_TOGGLE ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;
                wardrobe.setHidden(player, slot, !wardrobe.hidden(player, slot));
                draw(player, top);
            }
            case PREVIEW -> {
                player.closeInventory();
                preview(player);
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    /** A Mannequin in front of the player, in their skin and look, seen by them alone for a few seconds. */
    @SuppressWarnings("UnstableApiUsage")
    public void preview(Player player) {
        Location eye = player.getLocation();
        var ahead = eye.getDirection().setY(0);
        if (ahead.lengthSquared() < 1e-4) ahead = new org.bukkit.util.Vector(0, 0, 1);
        Location at = eye.clone().add(ahead.normalize().multiply(2.5));
        at.setYaw(eye.getYaw() + 180);
        at.setPitch(0);
        PlayerProfile profile = player.getPlayerProfile();
        Map<EquipmentSlot, ItemStack> look = wardrobe.look(player);
        Mannequin doll = player.getWorld().spawn(at, Mannequin.class, m -> {
            m.setVisibleByDefault(false);
            m.setProfile(ResolvableProfile.resolvableProfile(profile));
            m.setDescription(null);
            m.setCustomNameVisible(false);
            m.setImmovable(true);
            m.setGravity(false);
            m.setSilent(true);
            m.setInvulnerable(true);
            m.setPersistent(false);
            var equipment = m.getEquipment();
            look.forEach(equipment::setItem);
            equipment.setBoots(player.getInventory().getBoots());   // a Mannequin is no Mob: it never drops these
        });
        player.showEntity(plugin, doll);
        lang.send(player, "wardrobe-previewing");
        Bukkit.getScheduler().runTaskLater(plugin, doll::remove, PREVIEW_TICKS);
    }
}
