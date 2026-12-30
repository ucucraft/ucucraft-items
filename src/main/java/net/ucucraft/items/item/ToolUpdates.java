package net.ucucraft.items.item;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.inventory.ItemStack;

/** Items keep the tool rules they were crafted with, so an older tool gets its new ones when it starts on such a block. */
public final class ToolUpdates implements Listener {

    private final ItemFactory items;

    public ToolUpdates(ItemFactory items) {
        this.items = items;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDig(BlockDamageEvent event) {
        ItemStack tool = event.getPlayer().getInventory().getItemInMainHand();
        if (items.updateHarvests(tool, event.getBlock().getType())) event.getPlayer().getInventory().setItemInMainHand(tool);
    }
}
