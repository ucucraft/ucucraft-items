package net.ucucraft.items.item;

import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** A thrown harpoon hits for its own weapon.thrown: the game gives every trident in flight the same 8. */
public final class HarpoonListener implements Listener {

    private static final double TRIDENT = 8;

    private final ItemFactory items;

    public HarpoonListener(ItemFactory items) {
        this.items = items;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Trident trident)) {
            return;
        }
        ItemDef def = items.def(items.idOf(trident.getItemStack()));
        if (def != null && def.weapon() != null) {
            event.setDamage(Math.max(0, event.getDamage() - TRIDENT + def.weapon().thrown()));
        }
    }
}
