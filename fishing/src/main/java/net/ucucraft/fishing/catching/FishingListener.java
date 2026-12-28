package net.ucucraft.fishing.catching;

import net.ucucraft.fishing.ActionBars;
import net.ucucraft.fishing.FishingPlugin;
import net.ucucraft.fishing.model.Bait;
import net.ucucraft.fishing.model.CatchContext;
import net.ucucraft.fishing.model.FishKind;
import net.ucucraft.fishing.model.Rod;
import net.ucucraft.fishing.model.Stock;
import org.bukkit.Statistic;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Replaces the vanilla catch. On the cast it checks the rod's era and sets the bite wait from
 * rod, bait, stock and rain. When the player reels at a bite it decides treasure, junk or a
 * fish; a fish that fights goes to {@link Reels}, otherwise it lands at once.
 */
public final class FishingListener implements Listener {

    private final FishingPlugin plugin;

    public FishingListener(FishingPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        if (plugin.reels().active(player)) {
            event.setCancelled(true);
            // FAILED_ATTEMPT is also what the server fires when the vanilla bite on the hook runs out, a second
            // or so into the fight: that is not the player letting go, so it must not end the fight.
            switch (event.getState()) {
                case REEL_IN, CAUGHT_FISH, CAUGHT_ENTITY, IN_GROUND -> plugin.reels().giveUp(player);
                default -> { }
            }
            return;
        }
        switch (event.getState()) {
            case FISHING -> cast(event, player);
            case BITE -> {
                if (plugin.settings().minigame().biteCue()) ActionBars.send(plugin, player, plugin.lang().plain("catch.bite"), 1200);
            }
            case CAUGHT_FISH -> caught(event, player);
            default -> { }
        }
    }

    /**
     * The server counts a catch when the vanilla loot it rolled was a fish, whatever this plugin made of it, and
     * never sees a fish that fought. {@link Catches#land} counts every landed fish once instead.
     */
    @EventHandler(ignoreCancelled = true)
    public void count(PlayerStatisticIncrementEvent event) {
        if (event.getStatistic() == Statistic.FISH_CAUGHT) event.setCancelled(true);
    }

    private EquipmentSlot hand(PlayerFishEvent event) {
        return event.getHand() == null ? EquipmentSlot.HAND : event.getHand();
    }

    private void cast(PlayerFishEvent event, Player player) {
        ItemStack rodStack = player.getInventory().getItem(hand(event));
        Rod rod = plugin.rodOf(rodStack);
        if (rod == null) return;
        if (!plugin.countries().reached(player, rod.era())) {
            event.setCancelled(true);
            plugin.lang().send(player, "catch.rod-era", "era", rod.era());
            return;
        }
        rod = plugin.tuned(player, rod);
        FishHook hook = event.getHook();
        Bait bait = plugin.baitOf(other(player, hand(event)));
        Stock stock = plugin.water().stock(player.getLocation());
        var s = plugin.settings();
        double factor = rod.lure() * (bait == null ? 1 : bait.lure());
        if (s.stocks().enabled()) factor *= stock.waitFactor(s.stocks().waitPenalty());
        var conditions = plugin.weather().conditions(player.getLocation());
        if (conditions != null && conditions.contains("rain")) factor *= s.catching().rainWait();
        int min = Math.max(20, (int) (hook.getMinWaitTime() * factor));
        int max = Math.max(min + 1, (int) (hook.getMaxWaitTime() * factor));
        hook.setWaitTime(min, max);
        if (s.stocks().enabled() && stock.level() < s.stocks().warnBelow()) {
            String key = stock.level() < s.stocks().fishedOutBelow() ? "stock.fished-out" : "stock.thin";
            ActionBars.send(plugin, player, plugin.lang().plain(key, "percent", String.valueOf((int) Math.round(stock.level() * 100))));
        }
    }

    private void caught(PlayerFishEvent event, Player player) {
        if (!(event.getCaught() instanceof Item caught)) return;
        EquipmentSlot hand = hand(event);
        ItemStack rodStack = player.getInventory().getItem(hand);
        Rod rod = plugin.rodOf(rodStack);
        rod = plugin.tuned(player, rod == null ? Rod.PLAIN : rod);
        FishHook hook = event.getHook();
        Bait bait = plugin.baitOf(other(player, hand));
        CatchContext context = plugin.water().read(hook.getLocation(), player, rodStack, rod, bait);
        var catching = plugin.settings().catching();
        var random = ThreadLocalRandom.current();

        double roll = random.nextDouble();
        double treasure = catching.treasureChance(context.luck());
        if (roll < treasure) {
            caught.setItemStack(plugin.treasure().roll(context, true));
            event.setExpToDrop(catching.xp().values().stream().max(Integer::compare).orElse(5) / 2);
            ActionBars.send(plugin, player, plugin.lang().plain("catch.treasure"));
            plugin.getServer().getPluginManager().callEvent(new net.ucucraft.items.api.FishLandedEvent(player, null, null));
            return;
        }
        FishKind kind = roll < treasure + catching.junkChance(context.luck()) ? null : plugin.table().pick(context, random.nextDouble());
        if (kind == null) {
            caught.setItemStack(plugin.treasure().junk());
            event.setExpToDrop(1);
            return;
        }

        Outcome outcome = new Outcome(kind, context, rod, hand, plugin.water().stockKey(hook.getLocation()));
        var m = plugin.settings().minigame();
        int over = outcome.overmatch();
        boolean fights = m.enabled() && (kind.minigame() != null ? kind.minigame() : m.byDefault());
        boolean snaps = over > m.snapMargin() || (!fights && over > 0 && random.nextDouble() < over * m.snapChancePerPoint());
        if (snaps) {
            event.setCancelled(true);
            hook.remove();
            plugin.catches().snapped(player, outcome);
            return;
        }
        if (fights) {
            event.setCancelled(true);
            plugin.reels().start(player, hook, outcome);
            return;
        }
        caught.setItemStack(plugin.catches().land(player, outcome));
        event.setExpToDrop(plugin.catches().xp(kind));
    }

    private static ItemStack other(Player player, EquipmentSlot rodHand) {
        return player.getInventory().getItem(rodHand == EquipmentSlot.OFF_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND);
    }
}
