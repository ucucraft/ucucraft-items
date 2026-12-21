package net.ucucraft.items.wardrobe;

import org.bukkit.inventory.EquipmentSlot;

/**
 * A hat or coat cut from a mob (cosmetics.yml, written by ucucraft-mobs art/cosmetics.py).
 * slot: HEAD or CHEST. legs: the coat hangs below the waist and is also drawn over the legs.
 */
public record Cosmetic(String id, EquipmentSlot slot, String piece, String mob, boolean legs) {
}
