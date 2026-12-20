package net.ucucraft.items.item;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Immutable definition of a custom item loaded from config.
 * slot: where it is worn when it has no equipment model of its own (a hat drawn by its item model), or null.
 * {@code placeholderShape} and {@code placeholderColors} describe the drawn icon the pack seeds for items
 * that have no built-in texture: fish, rod, bait, bottle or chart.
 * {@code fuelTicks} is the burn time in a furnace, or null when the item must not burn at all.
 * {@code vanillaUses} lets furnaces, campfires and villagers treat it as its base material (fish cook as cod).
 * usePose: the arm pose held while right-click is held (spyglass raises the hand to the head), or null.
 * boost: false on wings worn in place of an elytra that fireworks and riptide must not push (GliderListener).
 * flight: wings that flap the wearer upward while jump is held, for a short time and then a cooldown, or null.
 */
public record ItemDef(
        String id,
        Material material,
        String name,
        NamespacedKey itemModel,
        NamespacedKey equippableModel,
        Integer maxStackSize,
        EquipmentSlot slot,
        List<String> lore,
        Food food,
        Integer maxDamage,
        String placeholderShape,
        List<String> placeholderColors,
        Integer fuelTicks,
        boolean vanillaUses,
        String usePose,
        boolean boost,
        Flight flight
) {
    /**
     * Eaten or drunk. seconds is the time to consume; remainder is what is left in hand (a bowl, a bottle);
     * effects are potion effects applied when consumed.
     */
    /** ticks of lift per charge, upward speed in blocks per tick, and the cooldown once a charge is spent. */
    public record Flight(int ticks, double lift, int cooldownTicks) {
    }

    public record Food(int nutrition, float saturation, boolean always, float seconds, boolean drink,
                       Material remainder, List<org.bukkit.potion.PotionEffect> effects) {
    }
}
