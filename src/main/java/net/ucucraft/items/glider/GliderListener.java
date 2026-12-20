package net.ucucraft.items.glider;

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import net.ucucraft.items.config.Lang;
import net.ucucraft.items.item.ItemDef;
import net.ucucraft.items.item.ItemFactory;
import net.ucucraft.items.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wings declared with {@code boost: false} (the hang glider and the other mob wings) fly on elytra physics but
 * take no push: a firework rocket does nothing and stays in hand, and a riptide trident does not launch the
 * wearer while they are worn, so the wings can only trade height for distance, never climb.
 * <p>
 * The client moves itself on a riptide before the server hears of it, so cancelling the event alone would
 * still fling the player. The listener remembers how each wearer was last moving and sends that back.
 * <p>
 * Wings with {@code flight} (the Tempest Wings) also flap: holding jump in the air lifts the wearer for a
 * charge of a few ticks. Landing refills the charge; spending all of it starts a cooldown, shown as the sweep
 * over the wings in the inventory, before they flap again.
 */
public final class GliderListener implements Listener {

    private final ItemFactory items;
    private final Lang lang;
    /** How each player wearing unboostable wings last moved, in blocks per move. */
    private final Map<UUID, Vector> motion = new HashMap<>();
    /** Ticks of flight left in the charge of each player wearing flying wings. */
    private final Map<UUID, Integer> charge = new HashMap<>();
    /** Server tick at which each player's spent wings recharge. */
    private final Map<UUID, Integer> resting = new HashMap<>();

    public GliderListener(ItemFactory items, Lang lang) {
        this.items = items;
        this.lang = lang;
    }

    /** Whether the player wears wings that nothing may push. */
    private boolean unboostable(Player player) {
        ItemStack chest = player.getInventory().getChestplate();
        if (chest == null || chest.getType() != Material.ELYTRA) return false;
        ItemDef def = items.def(items.idOf(chest));
        return def != null && !def.boost();
    }

    private void tell(Player player) {
        String message = lang.raw("glider-no-boost");
        if (message != null) player.sendActionBar(Text.parse(message));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void boost(PlayerElytraBoostEvent event) {
        if (!unboostable(event.getPlayer())) return;
        event.setShouldConsume(false);
        event.setCancelled(true);
        tell(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void riptide(PlayerRiptideEvent event) {
        Player player = event.getPlayer();
        if (!unboostable(player)) return;
        event.setCancelled(true);
        Vector before = motion.get(player.getUniqueId());
        player.setVelocity(before != null ? before : new Vector());
        tell(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        ItemStack chest = player.getInventory().getChestplate();
        if (chest == null || chest.getType() != Material.ELYTRA) {
            motion.remove(player.getUniqueId());
            return;
        }
        if (!unboostable(player)) return;
        motion.put(player.getUniqueId(), event.getTo().toVector().subtract(event.getFrom().toVector()));
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        motion.remove(id);
        charge.remove(id);
        resting.remove(id);
    }

    /** Every tick: flap the wearers of flying wings who hold jump in the air. */
    public void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack chest = player.getInventory().getChestplate();
            ItemDef def = chest == null || chest.getType() != Material.ELYTRA ? null : items.def(items.idOf(chest));
            UUID id = player.getUniqueId();
            if (def == null || def.flight() == null) {
                charge.remove(id);
                continue;
            }
            ItemDef.Flight flight = def.flight();
            boolean rested = now >= resting.getOrDefault(id, 0);
            boolean grounded = player.isOnGround() || player.isInWater() || player.isClimbing();
            if (grounded && rested) charge.put(id, flight.ticks());
            int left = charge.getOrDefault(id, 0);
            if (grounded || !rested || left <= 0 || player.isFlying() || player.isInsideVehicle()
                    || !player.getCurrentInput().isJump()) continue;
            Vector was = motion.getOrDefault(id, new Vector());
            player.setVelocity(new Vector(was.getX(), Math.max(was.getY(), flight.lift()), was.getZ()));
            player.setFallDistance(0);
            if (left % 6 == 0) {
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PHANTOM_FLAP, SoundCategory.PLAYERS, .6f, 1.4f);
            }
            player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 2, .3, 0, .3, .01);
            left--;
            charge.put(id, left);
            if (left == 0) {
                resting.put(id, now + flight.cooldownTicks());
                player.setCooldown(items.cooldownGroup(def.id()), flight.cooldownTicks());
            }
            meter(player, left, flight.ticks());
        }
    }

    private void meter(Player player, int left, int total) {
        String text = lang.raw("glider-flight");
        if (text == null) return;
        int cells = 10, full = (int) Math.ceil(cells * left / (double) total);
        String bar = "<#9fe8ff>" + "▮".repeat(full) + "</#9fe8ff><dark_gray>" + "▮".repeat(cells - full) + "</dark_gray>";
        player.sendActionBar(Text.parse(text.replace("<bar>", bar)));
    }
}
