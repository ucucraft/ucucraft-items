package net.ucucraft.items.armor;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.ucucraft.items.util.Keys;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;

import java.util.Locale;

/**
 * Applies rebalanced armor values (by overwriting each worn piece's attribute
 * modifiers) and refreshes full-set potion effects.
 */
public final class ArmorService {

    private static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final Plugin plugin;
    private final Keys keys;
    private final ArmorTiers tiers;

    private int stampVersion = 1;
    private int effectDuration = 120;
    private boolean ambient = true;
    private boolean particles = false;
    private boolean icon = true;

    public ArmorService(Plugin plugin, Keys keys, ArmorTiers tiers) {
        this.plugin = plugin;
        this.keys = keys;
        this.tiers = tiers;
    }

    public void configure(ConfigurationSection armor) {
        this.stampVersion = armor.getInt("stamp-version", 1);
        ConfigurationSection bonus = armor.getConfigurationSection("set-bonus");
        if (bonus != null) {
            this.effectDuration = bonus.getInt("duration-ticks", 120);
            this.ambient = bonus.getBoolean("ambient", true);
            this.particles = bonus.getBoolean("particles", false);
            this.icon = bonus.getBoolean("icon", true);
        }
    }

    /** Overwrites the item's armor attributes with the configured tier values. */
    public boolean stamp(ItemStack item) {
        ArmorTier tier = tiers.tierOf(item);
        if (tier == null) {
            return false;
        }
        EquipmentSlot slot = ArmorTiers.slotOf(item.getType());
        PieceStats stats = slot == null ? null : tier.pieces().get(slot);
        if (stats == null) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        EquipmentSlotGroup group = groupOf(slot);
        Multimap<Attribute, AttributeModifier> modifiers = LinkedHashMultimap.create();
        add(modifiers, Attribute.ARMOR, "armor", slot, stats.armor(), group);
        if (stats.toughness() != 0) {
            add(modifiers, Attribute.ARMOR_TOUGHNESS, "toughness", slot, stats.toughness(), group);
        }
        if (stats.knockbackResistance() != 0) {
            add(modifiers, Attribute.KNOCKBACK_RESISTANCE, "kb", slot, stats.knockbackResistance(), group);
        }
        keepForeign(meta.getAttributeModifiers(), modifiers);
        meta.setAttributeModifiers(modifiers);
        meta.getPersistentDataContainer().set(keys.armorStamp, PersistentDataType.INTEGER, stampVersion);
        item.setItemMeta(meta);
        return true;
    }

    /** Carries over what other plugins put on the piece, such as a blacksmith's modifier. */
    private void keepForeign(Multimap<Attribute, AttributeModifier> old, Multimap<Attribute, AttributeModifier> now) {
        if (old == null) {
            return;
        }
        String own = keys.of("own").getNamespace();
        old.forEach((attribute, modifier) -> {
            String namespace = modifier.getKey().getNamespace();
            if (!namespace.equals(own) && !namespace.equals(NamespacedKey.MINECRAFT)) {
                now.put(attribute, modifier);
            }
        });
    }

    private void add(Multimap<Attribute, AttributeModifier> map, Attribute attribute,
                     String name, EquipmentSlot slot, double value, EquipmentSlotGroup group) {
        NamespacedKey key = keys.of("uc_" + name + "_" + slot.name().toLowerCase(Locale.ROOT));
        map.put(attribute, new AttributeModifier(key, value, AttributeModifier.Operation.ADD_NUMBER, group));
    }

    private boolean isStamped(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        Integer version = item.getItemMeta().getPersistentDataContainer()
                .get(keys.armorStamp, PersistentDataType.INTEGER);
        return version != null && version == stampVersion;
    }

    /** Stamps any worn managed piece that is out of date. */
    public void stampWorn(Player player) {
        PlayerInventory inv = player.getInventory();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir() || isStamped(item)) {
                continue;
            }
            if (stamp(item)) {
                inv.setItem(slot, item);
            }
        }
    }

    /** Applies the full-set effects for the tier the player is fully wearing. */
    public void refreshSetEffects(Player player) {
        PlayerInventory inv = player.getInventory();
        ArmorTier common = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ArmorTier tier = tiers.tierOf(inv.getItem(slot));
            if (tier == null) {
                return;
            }
            if (common == null) {
                common = tier;
            } else if (common != tier) {
                return;
            }
        }
        if (common == null) {
            return;
        }
        for (SetEffect effect : common.setEffects()) {
            player.addPotionEffect(new PotionEffect(
                    effect.type(), effectDuration, effect.amplifier(), ambient, particles, icon));
        }
    }

    private static EquipmentSlotGroup groupOf(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> EquipmentSlotGroup.HEAD;
            case CHEST -> EquipmentSlotGroup.CHEST;
            case LEGS -> EquipmentSlotGroup.LEGS;
            case FEET -> EquipmentSlotGroup.FEET;
            default -> EquipmentSlotGroup.ARMOR;
        };
    }
}
