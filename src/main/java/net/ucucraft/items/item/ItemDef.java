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
 * usePose: the arm pose held while right-click is held (trident raises the fist overhead), or null.
 * boost: false on wings worn in place of an elytra that fireworks and riptide must not push (GliderListener).
 * weapon: melee and thrown damage in place of the base material's, or null.
 * cooldownTicks: the rest after each use, swept over this item alone and not others of its material; 0 for none.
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
        Flight flight,
        Weapon weapon,
        int cooldownTicks
) {
    /**
     * Eaten or drunk. seconds is the time to consume; remainder is what is left in hand (a bowl, a bottle);
     * effects are potion effects applied when consumed.
     */
    /** ticks of lift per charge, upward speed in blocks per tick, and the cooldown once a charge is spent. */
    public record Flight(int ticks, double lift, int cooldownTicks) {
    }

    /**
     * damage and speed are the totals a player sees on the item (a stone sword is 5 and 1.6). thrown is the
     * damage of a trident-based item that hits when thrown. repair is the material an anvil mends it with, or null.
     * mining is a tool's speed on its own blocks (iron is 6, diamond 8), or null for the base material's.
     * harvests are blocks it digs at that speed and collects although its base tool is too weak for them.
     * charge is a spear's damage per block a second of speed (iron is 0.95, diamond 1.075), or null likewise.
     */
    public record Weapon(double damage, double speed, double thrown, Material repair, Double mining, Double charge,
                         java.util.Set<Material> harvests) {
    }

    public record Food(int nutrition, float saturation, boolean always, float seconds, boolean drink,
                       Material remainder, List<org.bukkit.potion.PotionEffect> effects) {
    }
}
