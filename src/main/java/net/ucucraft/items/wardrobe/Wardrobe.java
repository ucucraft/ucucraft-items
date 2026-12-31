package net.ucucraft.items.wardrobe;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import net.ucucraft.items.config.Lang;
import net.ucucraft.items.item.ItemDef;
import net.ucucraft.items.item.ItemFactory;
import net.ucucraft.items.shimmer.Eras;
import net.ucucraft.items.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Two cosmetic slots, head and chest, kept in the player's persistent data (docs/DROPS.md in ucucraft-mobs).
 * Right-click a cosmetic to wear it; the piece it replaces goes back to the inventory. Other players see the
 * cosmetic where the helmet or chestplate would be: it is sent to them as an equipment change, so the real
 * armor still protects. A coat that hangs below the waist is drawn over the leggings too. Worn pieces never
 * drop on death, and the overlay is not sent while the wearer is invisible. An elytra or glider always shows
 * over a coat. The client draws its own player from the real inventory, so /wardrobe has a preview.
 */
public final class Wardrobe implements Listener {

    public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST);

    private final Plugin plugin;
    private final ItemFactory items;
    private final Lang lang;
    private final Map<String, Cosmetic> cosmetics = new LinkedHashMap<>();
    private final Map<EquipmentSlot, NamespacedKey> worn = new EnumMap<>(EquipmentSlot.class);
    private final Map<EquipmentSlot, NamespacedKey> hidden = new EnumMap<>(EquipmentSlot.class);

    public Wardrobe(Plugin plugin, ItemFactory items, Lang lang) {
        this.plugin = plugin;
        this.items = items;
        this.lang = lang;
        for (EquipmentSlot slot : SLOTS) {
            String name = slot == EquipmentSlot.HEAD ? "head" : "chest";
            worn.put(slot, new NamespacedKey(plugin, "wardrobe_" + name));
            hidden.put(slot, new NamespacedKey(plugin, "wardrobe_hide_" + name));
        }
    }

    // ------------------------------------------------------------------ definitions

    /** Reads cosmetics.yml from the jar and adds an item for each piece. Call after ItemFactory.load. */
    public void load(String namespace) {
        cosmetics.clear();
        loadItems(plugin.getConfig().getConfigurationSection("items"));
        var in = plugin.getResource("cosmetics.yml");
        if (in == null) return;
        ConfigurationSection section;
        try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            section = YamlConfiguration.loadConfiguration(reader).getConfigurationSection("cosmetics");
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Could not read cosmetics.yml: " + e.getMessage());
            return;
        }
        if (section == null) return;
        String template = lang.raw("cosmetic-name");
        for (String id : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(id);
            if (s == null || items.isKnown(id)) continue;
            EquipmentSlot slot = "head".equals(s.getString("slot")) ? EquipmentSlot.HEAD : EquipmentSlot.CHEST;
            Cosmetic c = new Cosmetic(id, slot, s.getString("piece", "hat"), s.getString("mob", id), s.getBoolean("legs"), false);
            String piece = lang.raw("cosmetic-pieces." + c.piece());
            String name = (template == null ? "<mob> <piece>" : template)
                    .replace("<piece>", piece == null ? c.piece() : piece).replace("<mob>", c.mob());
            List<String> lore = lang.rawList(slot == EquipmentSlot.HEAD ? "cosmetic-lore.head" : "cosmetic-lore.chest");
            items.register(new ItemDef(id, Material.PAPER, name, new NamespacedKey(namespace, id), null, 1, null,
                    List.copyOf(lore), null, null, null, List.of(), null, false, null, true, null, null, 0));
            cosmetics.put(id, c);
        }
    }

    /** Items of config.yml that can also be worn here: wardrobe: true, or leader for the leader of a country only. */
    private void loadItems(ConfigurationSection section) {
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String wardrobe = section.getString(id + ".wardrobe", "false");
            if (wardrobe.equals("false") || !items.isKnown(id)) continue;
            EquipmentSlot slot = "chest".equals(section.getString(id + ".slot")) ? EquipmentSlot.CHEST : EquipmentSlot.HEAD;
            cosmetics.put(id, new Cosmetic(id, slot, id, null, false, wardrobe.equals("leader")));
        }
    }

    /** Whether the player may wear the piece; says why not. */
    public boolean allowed(Player player, Cosmetic c) {
        if (!c.leader() || Eras.leads(player)) return true;
        lang.send(player, "wardrobe-leader-only");
        return false;
    }

    public Cosmetic cosmetic(ItemStack stack) {
        return cosmetics.get(items.idOf(stack));
    }

    public java.util.Collection<Cosmetic> all() {
        return java.util.Collections.unmodifiableCollection(cosmetics.values());
    }

    // ------------------------------------------------------------------ slots

    /** The piece worn in a slot, or null. */
    public ItemStack worn(Player player, EquipmentSlot slot) {
        byte[] bytes = player.getPersistentDataContainer().get(worn.get(slot), PersistentDataType.BYTE_ARRAY);
        if (bytes == null) return null;
        try {
            return ItemStack.deserializeBytes(bytes);
        } catch (RuntimeException broken) {
            return null;
        }
    }

    public boolean hidden(Player player, EquipmentSlot slot) {
        return player.getPersistentDataContainer().has(hidden.get(slot));
    }

    public void setHidden(Player player, EquipmentSlot slot, boolean hide) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (hide) pdc.set(hidden.get(slot), PersistentDataType.BYTE, (byte) 1);
        else pdc.remove(hidden.get(slot));
        refresh(player);
    }

    /** Wears one of the stack (taking it from the stack) and returns the piece it replaced, or null. */
    public ItemStack wear(Player player, ItemStack stack) {
        Cosmetic c = cosmetic(stack);
        if (c == null) return null;
        ItemStack piece = stack.clone();
        piece.setAmount(1);
        stack.setAmount(stack.getAmount() - 1);
        ItemStack old = worn(player, c.slot());
        player.getPersistentDataContainer().set(worn.get(c.slot()), PersistentDataType.BYTE_ARRAY, piece.serializeAsBytes());
        refresh(player);
        return old;
    }

    /** Takes the piece out of a slot and returns it, or null if the slot was empty. */
    public ItemStack takeOff(Player player, EquipmentSlot slot) {
        ItemStack old = worn(player, slot);
        player.getPersistentDataContainer().remove(worn.get(slot));
        refresh(player);
        return old;
    }

    /** Puts an item in the inventory, or at the player's feet when it is full; says so if it had to drop it. */
    public void give(Player player, ItemStack item) {
        if (item == null) return;
        for (ItemStack left : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItem(player.getLocation(), left);
            lang.send(player, "wardrobe-dropped", Map.of("item", Text.plain(left)));
        }
    }

    // ------------------------------------------------------------------ what others see

    /** The equipment a viewer should see on the wearer: the cosmetic where one is worn and shown, else the real piece. */
    public Map<EquipmentSlot, ItemStack> look(Player wearer) {
        Map<EquipmentSlot, ItemStack> out = new EnumMap<>(EquipmentSlot.class);
        var inv = wearer.getInventory();
        out.put(EquipmentSlot.HEAD, orAir(inv.getHelmet()));
        out.put(EquipmentSlot.CHEST, orAir(inv.getChestplate()));
        out.put(EquipmentSlot.LEGS, orAir(inv.getLeggings()));
        if (wearer.isInvisible() || wearer.hasPotionEffect(PotionEffectType.INVISIBILITY)) return out;
        ItemStack hat = shown(wearer, EquipmentSlot.HEAD);
        if (hat != null) out.put(EquipmentSlot.HEAD, overlay(hat, EquipmentSlot.HEAD));
        ItemStack coat = shown(wearer, EquipmentSlot.CHEST);
        if (coat != null && !glides(inv.getChestplate())) {
            out.put(EquipmentSlot.CHEST, overlay(coat, EquipmentSlot.CHEST));
            Cosmetic c = cosmetic(coat);
            if (c != null && c.legs()) out.put(EquipmentSlot.LEGS, overlay(coat, EquipmentSlot.LEGS));
        }
        return out;
    }

    private ItemStack shown(Player player, EquipmentSlot slot) {
        if (hidden(player, slot)) return null;
        ItemStack piece = worn(player, slot);
        return piece != null && cosmetic(piece) != null ? piece : null;
    }

    public boolean wearsAny(Player player) {
        return shown(player, EquipmentSlot.HEAD) != null || shown(player, EquipmentSlot.CHEST) != null;
    }

    /** A copy of the piece that is worn in a slot: a hat drawn by its item model, a coat by its equipment layer. */
    public ItemStack overlay(ItemStack piece, EquipmentSlot slot) {
        Cosmetic c = cosmetic(piece);
        ItemStack copy = c == null ? piece.clone() : items.build(c.id());
        var meta = copy.getItemMeta();
        var equippable = meta.getEquippable();
        equippable.setSlot(slot);
        ItemDef def = c == null ? null : items.def(c.id());
        equippable.setModel(slot == EquipmentSlot.HEAD || def == null ? null : def.itemModel());
        equippable.setCameraOverlay(null);
        meta.setEquippable(equippable);
        copy.setItemMeta(meta);
        return copy;
    }

    @SuppressWarnings("UnstableApiUsage")
    private static boolean glides(ItemStack chest) {
        return chest != null && (chest.getType() == Material.ELYTRA
                || chest.hasData(io.papermc.paper.datacomponent.DataComponentTypes.GLIDER));
    }

    private static ItemStack orAir(ItemStack item) {
        return item == null ? ItemStack.empty() : item;
    }

    /** Sends the wearer's look to everyone who sees them, on the next tick (after the server's own packets). */
    public void refresh(Player wearer) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!wearer.isOnline()) return;
            Map<EquipmentSlot, ItemStack> look = look(wearer);
            for (Player viewer : wearer.getTrackedBy()) viewer.sendEquipmentChange(wearer, look);
        });
    }

    /** A safety net for equipment packets the server sends on its own (durability, hand swaps). */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Cosmetic hat = cosmetic(worn(player, EquipmentSlot.HEAD));
            // Whoever stops leading gets the crown back in the inventory.
            if (hat != null && !allowed(player, hat)) give(player, takeOff(player, EquipmentSlot.HEAD));
            if (wearsAny(player)) refresh(player);
        }
    }

    // ------------------------------------------------------------------ events

    @EventHandler(priority = EventPriority.HIGH)
    public void use(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack hand = event.getItem();
        Cosmetic c = cosmetic(hand);
        if (c == null) return;
        Player player = event.getPlayer();
        var block = event.getClickedBlock();
        if (block != null && block.getType().isInteractable() && !player.isSneaking()
                && event.useInteractedBlock() != org.bukkit.event.Event.Result.DENY) {
            return;   // a door or a chest wins over putting the hat on
        }
        event.setCancelled(true);
        // The client puts an item that is also armor on by itself; tell it that it did not happen.
        if (hand.getType() != Material.PAPER) Bukkit.getScheduler().runTask(plugin, player::updateInventory);
        if (!allowed(player, c)) return;
        String name = Text.plain(hand);
        give(player, wear(player, hand));
        lang.send(player, "wardrobe-worn", Map.of("item", name));
    }

    @EventHandler
    public void track(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof Player wearer) || !wearsAny(wearer)) return;
        Player viewer = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (viewer.isOnline() && wearer.isOnline() && viewer.canSee(wearer)) viewer.sendEquipmentChange(wearer, look(wearer));
        }, 2);
    }

    @EventHandler
    public void armor(PlayerArmorChangeEvent event) {
        if (wearsAny(event.getPlayer())) refresh(event.getPlayer());
    }

    @EventHandler
    public void join(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler
    public void world(PlayerChangedWorldEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void invisibility(EntityPotionEffectEvent event) {
        if (event.getEntity() instanceof Player player && event.getModifiedType().equals(PotionEffectType.INVISIBILITY)) {
            // Again once the wearer's own invisibility flag has followed the effect.
            refresh(player);
            Bukkit.getScheduler().runTaskLater(plugin, () -> refresh(player), 3);
        }
    }
}
