package net.ucucraft.fishing.catching;

import net.ucucraft.fishing.ActionBars;
import net.ucucraft.fishing.FishingPlugin;
import net.ucucraft.fishing.data.Journals;
import net.ucucraft.fishing.data.Records;
import net.ucucraft.fishing.model.Bait;
import net.ucucraft.fishing.model.FishKind;
import net.ucucraft.fishing.model.Sizes;
import net.ucucraft.fishing.model.Stock;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Statistic;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** What happens once a fish is landed, lost or snaps the line. */
public final class Catches {

    private final FishingPlugin plugin;

    public Catches(FishingPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Rolls the size, builds the stack and books the catch: journal, records, stock and bait.
     * The caller delivers the stack.
     */
    public ItemStack land(Player player, Outcome o) {
        // The server's own count is off (see FishingListener#count), so this is the only place that adds to it.
        player.incrementStatistic(Statistic.FISH_CAUGHT);
        FishKind kind = o.kind();
        double kg = Double.NaN;
        boolean record = false;
        if (kind.sized()) {
            kg = Sizes.roll(kind.size(), ThreadLocalRandom.current().nextDouble(),
                    plugin.settings().catching().sizeSkew(), o.rod().sizeBonus());
            record = plugin.records().beats(kind.id(), kg);
        }
        ItemStack stack = plugin.fishItems().build(kind, kg, player.getName(), o.place(), record);
        if (record) announceRecord(player, kind, kg, o.place());
        journal(player, kind, kg);
        takeStock(o);
        String name = plugin.fishItems().nameOf(kind);
        if (kind.sized()) {
            ActionBars.send(plugin, player, plugin.lang().parsed("catch.landed-sized", "fish", name,
                    "kg", net.ucucraft.fishing.item.FishItems.format(kg), "stars", plugin.fishItems().stars(Sizes.stars(kind.size(), kg))));
        } else {
            ActionBars.send(plugin, player, plugin.lang().parsed("catch.landed", "fish", name));
        }
        var landed = new net.ucucraft.items.api.FishLandedEvent(player, kind.id(), kind.rarity().key());
        plugin.getServer().getPluginManager().callEvent(landed);
        if (!landed.isBaitKept()) useBait(player, o.hand(), o.context().bait());
        if (landed.isDoubled()) {
            double second = kind.sized() ? Sizes.roll(kind.size(), ThreadLocalRandom.current().nextDouble(),
                    plugin.settings().catching().sizeSkew(), o.rod().sizeBonus()) : Double.NaN;
            give(player, plugin.fishItems().build(kind, second, player.getName(), o.place(), false));
        }
        return stack;
    }

    public int xp(FishKind kind) {
        return plugin.settings().catching().xp().getOrDefault(kind.rarity(), 1);
    }

    /** Throws the stack from {@code from} to the player like a vanilla catch and drops the xp. */
    public void deliver(Player player, Location from, ItemStack stack, int xp) {
        Location to = player.getLocation();
        if (from == null || !from.getWorld().equals(to.getWorld())) from = to;
        Item item = from.getWorld().dropItem(from, stack);
        Vector d = to.toVector().subtract(from.toVector());
        item.setVelocity(new Vector(d.getX() * 0.1, d.getY() * 0.1 + Math.sqrt(d.length()) * 0.08, d.getZ() * 0.1));
        if (xp > 0) to.getWorld().spawn(to.clone().add(0, 0.5, 0), ExperienceOrb.class, orb -> orb.setExperience(xp));
    }

    public void escaped(Player player, Outcome o, boolean useBait) {
        if (useBait) useBait(player, o.hand(), o.context().bait());
        ActionBars.send(plugin, player, plugin.lang().parsed("catch.escaped", "rarity", plugin.lang().raw("rarity." + o.kind().rarity().key())));
        sound(player, plugin.settings().minigame().loseSound());
    }

    /** Line snapped: the fish was too strong for the rod. Says how strong a line it needs. */
    public void snapped(Player player, Outcome o) {
        useBait(player, o.hand(), o.context().bait());
        player.damageItemStack(o.hand(), 3);
        ActionBars.send(plugin, player, plugin.lang().parsed("catch.snapped",
                "rarity", plugin.lang().raw("rarity." + o.kind().rarity().key()),
                "needed", String.valueOf(o.kind().strength() - plugin.settings().minigame().snapMargin()),
                "line", String.valueOf(o.rod().line())), 4000);
        sound(player, plugin.settings().minigame().loseSound());
    }

    void sound(Player player, String key) {
        if (key == null || key.isBlank()) return;
        try {
            player.playSound(Sound.sound(Key.key(key), Sound.Source.PLAYER, 1f, 1f));
        } catch (RuntimeException ignored) {
            // A bad key in config should not break catching.
        }
    }

    private void takeStock(Outcome o) {
        var s = plugin.settings().stocks();
        if (!s.enabled()) return;
        double season = s.season(o.context().season());
        Stock now = plugin.stocks().get(o.stockKey(), s.perHour(), season);
        double cost = o.kind().stockCost() * (o.context().bait() == null ? 1 : o.context().bait().stockCost());
        plugin.stocks().put(o.stockKey(), now.take(cost, s.capacity().get(o.context().habitat()), System.currentTimeMillis()));
    }

    /** Takes one bait from the hand opposite the rod, if it still holds that bait. */
    public void useBait(Player player, EquipmentSlot rodHand, Bait bait) {
        if (bait == null) return;
        EquipmentSlot other = rodHand == EquipmentSlot.OFF_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        ItemStack held = player.getInventory().getItem(other);
        if (plugin.baitOf(held) != bait) return;
        held.setAmount(held.getAmount() - 1);
        player.getInventory().setItem(other, held.getAmount() <= 0 ? null : held);
    }

    private void announceRecord(Player player, FishKind kind, double kg, String place) {
        Records.Entry previous = plugin.records().get(kind.id());
        plugin.records().set(kind.id(), new Records.Entry(player.getUniqueId(), player.getName(), kg, place, System.currentTimeMillis()));
        var s = plugin.settings();
        if (previous == null || !s.announceRecords() || kind.rarity().ordinal() < s.announceFrom().ordinal()) {
            plugin.lang().sendParsed(player, "records.personal", "fish", plugin.fishItems().nameOf(kind), "kg", net.ucucraft.fishing.item.FishItems.format(kg));
            return;
        }
        var line = plugin.lang().parsed("records.new", "player", player.getName(), "fish", plugin.fishItems().nameOf(kind),
                "kg", net.ucucraft.fishing.item.FishItems.format(kg), "place", plugin.fishItems().placeName(place));
        Bukkit.getServer().sendMessage(plugin.lang().mini(plugin.lang().raw("prefix")).append(line));
    }

    private void journal(Player player, FishKind kind, double kg) {
        Journals.Journal journal = plugin.journals().get(player.getUniqueId());
        if (!journal.record(kind.id(), kg)) return;
        int found = journal.discovered();
        int total = plugin.table().kinds().size();
        plugin.lang().sendParsed(player, "journal.new", "fish", plugin.fishItems().nameOf(kind),
                "found", String.valueOf(found), "total", String.valueOf(total));
        for (Map.Entry<Integer, Integer> milestone : plugin.settings().milestones().headMap(found, true).entrySet()) {
            if (!journal.claim(milestone.getKey())) continue;
            int rolls = milestone.getValue();
            var context = plugin.water().read(player.getLocation(), player, null, null, null);
            for (int i = 0; i < rolls; i++) give(player, plugin.treasure().roll(context, true));
            plugin.lang().send(player, "journal.milestone", "count", String.valueOf(milestone.getKey()), "rolls", String.valueOf(rolls));
        }
    }

    /** Into the inventory, the rest at the player's feet. */
    public void give(Player player, ItemStack stack) {
        if (stack == null) return;
        player.getInventory().addItem(stack).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
    }
}
