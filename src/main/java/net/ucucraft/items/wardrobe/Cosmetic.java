package net.ucucraft.items.wardrobe;

import org.bukkit.inventory.EquipmentSlot;

/**
 * A hat or coat cut from a mob (cosmetics.yml, written by ucucraft-mobs art/cosmetics.py).
 * An ordinary item with wardrobe: true in config.yml is one too; it has no mob.
 * slot: HEAD or CHEST. legs: the coat hangs below the waist and is also drawn over the legs.
 * leader: only the leader of a country may wear it.
 */
public record Cosmetic(String id, EquipmentSlot slot, String piece, String mob, boolean legs, boolean leader) {
}
