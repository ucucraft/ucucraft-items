package net.ucucraft.items.api;

import org.bukkit.entity.Item;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Fired when shimmer takes a thrown item apart, before anything is dropped. Listeners may add to
 * or remove from {@link #getDrops()} (Skills adds back reclaimed templates) and adjust
 * {@link #getRemainder()}, the part of the stack shimmer leaves whole.
 * Also fired for other plugins' glinting tokens (class scrolls), with no drops and the token itself as the
 * remainder; a token nobody changes just floats.
 */
public final class ShimmerDissolveEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Item entity;
    private final ItemStack original;
    private final List<ItemStack> drops;
    private final double durability;
    private ItemStack remainder;

    public ShimmerDissolveEvent(Item entity, ItemStack original, List<ItemStack> drops,
                                ItemStack remainder, double durability) {
        this.entity = entity;
        this.original = original;
        this.drops = drops;
        this.remainder = remainder;
        this.durability = durability;
    }

    /** The item entity in the shimmer; it is removed after the event. */
    public Item getEntity() {
        return entity;
    }

    /** A copy of the stack as it entered the shimmer, enchantments and trim included. */
    public ItemStack getOriginal() {
        return original.clone();
    }

    /** What shimmer drops at the surface. Mutable. */
    public List<ItemStack> getDrops() {
        return drops;
    }

    /**
     * What floats back up whole, or {@code null}: an item with no recipe, washed of its
     * enchantments and trim (curses stay), or the part of a stack too small to uncraft.
     */
    public ItemStack getRemainder() {
        return remainder;
    }

    public void setRemainder(ItemStack remainder) {
        this.remainder = remainder;
    }

    /** Remaining durability, 0 to 1; 1 for items without durability. */
    public double getDurability() {
        return durability;
    }

    /** Who threw the item, or {@code null} if no player did. */
    public UUID getThrower() {
        return entity.getThrower();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
