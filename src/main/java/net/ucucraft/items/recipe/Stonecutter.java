package net.ucucraft.items.recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.plugin.Plugin;

/** The stonecutter also cuts wood, and every cut has a chance to give one more of what it makes. */
public final class Stonecutter implements Listener {

    /** The input and the result as they were when the player took from the result slot. */
    private record Cut(StonecutterInventory cutter, ItemStack input, ItemStack result) {}

    private final Plugin plugin;
    private final Map<UUID, Cut> cuts = new HashMap<>();

    public Stonecutter(Plugin plugin) {
        this.plugin = plugin;
    }

    // ---- wood ----

    public void registerWood() {
        if (!plugin.getConfig().getBoolean("stonecutter.wood", true)) return;
        for (Material planks : Material.values()) {
            if (planks.isLegacy() || !planks.name().endsWith("_PLANKS")) continue;
            String wood = planks.name().substring(0, planks.name().length() - "_PLANKS".length());
            boolean bamboo = wood.equals("BAMBOO");
            Material log = first(wood + "_LOG", wood + "_STEM", bamboo ? "BAMBOO_BLOCK" : null);
            Material bark = first(wood + "_WOOD", wood + "_HYPHAE");
            Material strippedLog = log == null ? null : first("STRIPPED_" + log.name());
            Material strippedBark = bark == null ? null : first("STRIPPED_" + bark.name());
            Material stairs = first(wood + "_STAIRS"), slab = first(wood + "_SLAB"), fence = first(wood + "_FENCE");

            List<Material> whole = java.util.stream.Stream.of(log, strippedLog, bark, strippedBark).filter(Objects::nonNull).toList();
            int perLog = bamboo ? 2 : 4;
            cut("log", whole, planks, perLog);
            cut("log", whole, stairs, perLog);
            cut("log", whole, slab, perLog * 2);
            cut("log", whole, fence, perLog);
            if (log != null) cut("log", List.of(log), strippedLog, 1);
            if (bark != null) cut("bark", List.of(bark), strippedBark, 1);

            List<Material> plank = List.of(planks);
            cut("planks", plank, stairs, 1);
            cut("planks", plank, slab, 2);
            cut("planks", plank, fence, 1);
            cut("planks", plank, first(wood + "_BUTTON"), 1);
            cut("planks", plank, first(wood + "_MOSAIC"), 1);
            cut(planks.name().toLowerCase(Locale.ROOT), plank, Material.STICK, 2);
        }
    }

    private void cut(String from, List<Material> input, Material result, int amount) {
        if (result == null || input.isEmpty()) return;
        NamespacedKey key = new NamespacedKey(plugin, "cut_" + result.name().toLowerCase(Locale.ROOT) + "_from_" + from);
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(new StonecuttingRecipe(key, new ItemStack(result, amount), new RecipeChoice.MaterialChoice(new ArrayList<>(input))));
    }

    private static Material first(String... names) {
        return Arrays.stream(names).filter(Objects::nonNull).map(Material::getMaterial).filter(Objects::nonNull).findFirst().orElse(null);
    }

    // ---- the extra block ----

    /**
     * What a click cut is read off the input that is gone afterwards, before the player can do
     * anything else in the window: at their next click or drag, when it closes or a tick later.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void beforeClick(InventoryClickEvent event) {
        settle(event.getWhoClicked().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        settle(event.getWhoClicked().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClose(InventoryCloseEvent event) {
        settle(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory() instanceof StonecutterInventory cutter) || event.getSlotType() != InventoryType.SlotType.RESULT) return;
        ItemStack input = cutter.getInputItem(), result = event.getCurrentItem();
        if (input == null || input.isEmpty() || result == null || result.isEmpty()) return;
        UUID id = event.getWhoClicked().getUniqueId();
        cuts.put(id, new Cut(cutter, input.clone(), result.asOne()));
        Bukkit.getScheduler().runTask(plugin, () -> settle(id));
    }

    private void settle(UUID id) {
        Cut cut = cuts.remove(id);
        Player player = cut == null ? null : Bukkit.getPlayer(id);
        if (player == null) return;
        ItemStack left = cut.cutter().getInputItem();
        int times = cut.input().getAmount() - (left == null || left.isEmpty() ? 0 : left.getAmount());
        double chance = plugin.getConfig().getDouble("stonecutter.bonus-chance", 0.2);
        int extra = 0;
        for (int i = 0; i < times; i++) {
            if (ThreadLocalRandom.current().nextDouble() < chance) extra++;
        }
        if (extra == 0) return;
        player.give(cut.result().asQuantity(extra));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.4f, 1.6f);
    }
}
