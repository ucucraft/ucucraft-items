package net.ucucraft.items.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired by Fishing when a player lands a fish, or pulls up treasure. Listeners may ask for a second
 * fish of the same kind or let the bait stay on the hook.
 */
public final class FishLandedEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String kind;
    private final String rarity;
    private boolean doubled;
    private boolean baitKept;

    /** kind and rarity are Fishing's ids; a treasure has neither. */
    public FishLandedEvent(Player player, String kind, String rarity) {
        super(player);
        this.kind = kind;
        this.rarity = rarity;
    }

    public boolean isTreasure() {
        return kind == null;
    }

    public String getKind() {
        return kind;
    }

    /** common, uncommon and so on; null for a treasure. */
    public String getRarity() {
        return rarity;
    }

    public boolean isDoubled() {
        return doubled;
    }

    public void setDoubled(boolean doubled) {
        this.doubled = doubled;
    }

    public boolean isBaitKept() {
        return baitKept;
    }

    public void setBaitKept(boolean baitKept) {
        this.baitKept = baitKept;
    }


    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
