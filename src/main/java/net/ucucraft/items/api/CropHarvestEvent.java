package net.ucucraft.items.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired by Farming when a player harvests one of its ripe crops, before the produce drops.
 */
public final class CropHarvestEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String crop;
    private int amount;

    public CropHarvestEvent(Player player, String crop, int amount) {
        super(player);
        this.crop = crop;
        this.amount = amount;
    }

    public String getCrop() {
        return crop;
    }

    /** How much produce drops. */
    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }


    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
