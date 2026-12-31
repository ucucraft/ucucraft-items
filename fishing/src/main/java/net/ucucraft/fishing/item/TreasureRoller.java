package net.ucucraft.fishing.item;

import net.kyori.adventure.text.format.TextDecoration;
import net.ucucraft.fishing.FishingPlugin;
import net.ucucraft.fishing.config.Settings;
import net.ucucraft.fishing.model.CatchContext;
import net.ucucraft.fishing.model.Range;
import net.ucucraft.fishing.model.Weighted;
import net.ucucraft.fishing.world.WaterReader;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Rolls treasure.yml. Scrolls use the same tag as the Mobs regional finds. */
public final class TreasureRoller {

    private static final NamespacedKey SCROLL = new NamespacedKey("ucucraftskills", "scroll_class");
    private final FishingPlugin plugin;

    public TreasureRoller(FishingPlugin plugin) {
        this.plugin = plugin;
    }

    /** One treasure for this water. Coffers pass {@code allowBottle = false}. */
    public ItemStack roll(CatchContext c, boolean allowBottle) {
        Settings.Treasure t = plugin.settings().treasure();
        var random = ThreadLocalRandom.current();
        List<Weighted.Entry<String>> categories = new ArrayList<>();
        t.categories().forEach((k, w) -> {
            if (allowBottle || !k.equals("bottle")) categories.add(new Weighted.Entry<>(k, w));
        });
        String category = Weighted.pick(categories, random.nextDouble());
        ItemStack out = category == null ? null : switch (category) {
            case "supply" -> supply(t, c.region());
            case "template" -> template(t, c);
            case "bottle" -> plugin.items().create("message_bottle");
            case "scroll" -> scroll(t, c.region());
            default -> null;
        };
        return out != null ? out : vanilla(t);
    }

    private ItemStack supply(Settings.Treasure t, String region) {
        Map<String, Range> pool = region == null ? null : t.suppliesByRegion().get(region);
        if (pool == null || pool.isEmpty()) pool = t.supplies();
        if (pool.isEmpty()) return null;
        var entry = new ArrayList<>(pool.entrySet()).get(ThreadLocalRandom.current().nextInt(pool.size()));
        Material m = Material.matchMaterial(entry.getKey());
        if (m == null) return null;
        Range r = entry.getValue();
        int amount = (int) Math.round(r.min() + ThreadLocalRandom.current().nextDouble() * (r.max() - r.min()));
        return new ItemStack(m, Math.max(1, amount));
    }

    private ItemStack template(Settings.Treasure t, CatchContext c) {
        List<Weighted.Entry<Settings.Template>> eligible = new ArrayList<>();
        for (var template : t.templates()) {
            if (template.habitats().isEmpty() || template.habitats().contains(c.habitat())) {
                eligible.add(new Weighted.Entry<>(template, template.weight()));
            }
        }
        Settings.Template pick = Weighted.pick(eligible, ThreadLocalRandom.current().nextDouble());
        if (pick == null) return null;
        if (pick.trim() != null) {
            Material m = Material.matchMaterial(pick.trim().toUpperCase(Locale.ROOT) + "_ARMOR_TRIM_SMITHING_TEMPLATE");
            return m == null ? null : new ItemStack(m);
        }
        return book(pick.book());
    }

    /** Enchantments the table never gives come at any level, the others at I. */
    private static ItemStack book(String id) {
        NamespacedKey key = id == null ? null : NamespacedKey.fromString(id);
        Enchantment enchantment = key == null ? null
                : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(key);
        if (enchantment == null) return null;
        int level = enchantment.isTreasure() ? 1 + ThreadLocalRandom.current().nextInt(enchantment.getMaxLevel()) : 1;
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        item.editMeta(EnchantmentStorageMeta.class, meta -> meta.addStoredEnchant(enchantment, level, true));
        return item;
    }

    private ItemStack scroll(Settings.Treasure t, String region) {
        List<String> pool = region == null ? null : t.scrollsByRegion().get(region);
        if (pool == null || pool.isEmpty()) pool = t.scrolls();
        if (pool.isEmpty()) return null;
        String profession = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        ItemStack item = tagged(SCROLL, profession, plugin.lang().plain("treasure.scroll", "class", WaterReader.title(profession)));
        item.editMeta(meta -> meta.setItemModel(new NamespacedKey("ucucraft", "class_scroll_" + profession)));
        return item;
    }

    private ItemStack tagged(NamespacedKey key, String value, net.kyori.adventure.text.Component name) {
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        });
        return item;
    }

    private ItemStack vanilla(Settings.Treasure t) {
        List<Weighted.Entry<String>> pool = new ArrayList<>();
        t.vanilla().forEach((k, w) -> pool.add(new Weighted.Entry<>(k, w)));
        String pick = Weighted.pick(pool, ThreadLocalRandom.current().nextDouble());
        Material m = pick == null ? null : Material.matchMaterial(pick);
        return new ItemStack(m == null ? Material.NAUTILUS_SHELL : m);
    }

    /** A junk item from config, or a stick. */
    public ItemStack junk() {
        List<Weighted.Entry<String>> pool = new ArrayList<>();
        plugin.settings().catching().junk().forEach((k, w) -> pool.add(new Weighted.Entry<>(k, w)));
        String pick = Weighted.pick(pool, ThreadLocalRandom.current().nextDouble());
        Material m = pick == null ? null : Material.matchMaterial(pick);
        return new ItemStack(m == null ? Material.STICK : m);
    }
}
