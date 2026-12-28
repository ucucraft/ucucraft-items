package net.ucucraft.items.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired by Fishing each time it reads the rod in a player's hand: on the cast and again when a fish
 * is on the hook. Listeners change what the rod is worth to this player; the item stays as it is.
 */
public final class RodTuneEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private int line;
    private double zone;
    private double lure;
    private double luck;
    private double sizeBonus;

    public RodTuneEvent(Player player, int line, double zone, double lure, double luck, double sizeBonus) {
        super(player);
        this.line = line;
        this.zone = zone;
        this.lure = lure;
        this.luck = luck;
        this.sizeBonus = sizeBonus;
    }

    /** The strongest fish the line holds. */
    public int getLine() {
        return line;
    }

    public void setLine(int line) {
        this.line = line;
    }

    /** Width of the hook zone in the fight, 0 to 1. */
    public double getZone() {
        return zone;
    }

    public void setZone(double zone) {
        this.zone = zone;
    }

    /** Bite wait multiplier; below 1 is faster. */
    public double getLure() {
        return lure;
    }

    public void setLure(double lure) {
        this.lure = lure;
    }

    /** Added to luck for treasure and rare fish. */
    public double getLuck() {
        return luck;
    }

    public void setLuck(double luck) {
        this.luck = luck;
    }

    /** Pushes sizes toward the top of a fish's range. */
    public double getSizeBonus() {
        return sizeBonus;
    }

    public void setSizeBonus(double sizeBonus) {
        this.sizeBonus = sizeBonus;
    }


    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
