package net.ucucraft.items.shimmer;

import net.ucucraft.items.UcucraftItemsPlugin;
import net.ucucraft.items.api.ShimmerApi;
import net.ucucraft.items.api.ShimmerDissolveEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks shimmer liquid blocks, persists them, and levitates players who
 * step into them. Backs {@link ShimmerApi}. Runs a background task that takes
 * thrown items apart (firing {@link ShimmerDissolveEvent}) and floats the rest to the surface.
 */
public final class ShimmerService implements ShimmerApi {

    private final UcucraftItemsPlugin plugin;
    private final File storageFile;
    private final Set<Location> blocks = ConcurrentHashMap.newKeySet();
    private final NamespacedKey settledKey;
    private final ShimmerSurfaces surfaces;
    /** Chunks with shimmer in them, as {@link org.bukkit.Chunk#getChunkKey}; rebuilt when blocks change. */
    private Map<World, Set<Long>> chunks = Map.of();
    private final ShimmerSprings springs;
    private int ticks;

    private Material material = Material.WATER;
    private int levitationDuration = 100;
    private int levitationAmplifier = 0;
    private List<java.util.regex.Pattern> neverReverse = List.of();
    private List<java.util.regex.Pattern> keepWhole = List.of();
    private BukkitTask tickTask;

    public ShimmerService(UcucraftItemsPlugin plugin) {
        this.plugin = plugin;
        this.storageFile = new File(plugin.getDataFolder(), "shimmer.yml");
        this.settledKey = new NamespacedKey(plugin, "shimmered");
        this.surfaces = new ShimmerSurfaces(this);
        this.springs = new ShimmerSprings(plugin, this);
        startTickTask();
    }

    public UcucraftItemsPlugin getPlugin() {
        return plugin;
    }

    public ShimmerSprings springs() {
        return springs;
    }

    /** Loads the springs and digs any new ones; once every plugin is up. */
    public void startSprings() {
        springs.start(plugin.getConfig().getConfigurationSection("shimmer.springs"));
    }

    Material liquid() {
        return material;
    }

    /** Draws the shimmer sheet over pools; register it as a listener. */
    public org.bukkit.event.Listener surfaces() {
        return surfaces;
    }

    public void configure(ConfigurationSection section) {
        surfaces.configure(section, plugin.getConfig().getString("resource-pack.namespace", "ucucraft"));
        surfaces.refreshAll();
        if (section == null) {
            return;
        }
        Material configured = Material.matchMaterial(section.getString("material", "WATER"));
        this.material = configured != null ? configured : Material.WATER;
        this.levitationDuration = section.getInt("levitation-duration-ticks", 100);
        this.levitationAmplifier = section.getInt("levitation-amplifier", 0);
        List<java.util.regex.Pattern> patterns = new ArrayList<>();
        for (String key : section.getStringList("never-reverse")) {
            patterns.add(glob(key.contains(":") ? key : "minecraft:" + key));
        }
        this.neverReverse = List.copyOf(patterns);
        List<java.util.regex.Pattern> keep = new ArrayList<>();
        for (String id : section.getStringList("keep-whole")) keep.add(glob(id));
        this.keepWhole = List.copyOf(keep);
    }

    private static java.util.regex.Pattern glob(String text) {
        return java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(text.toLowerCase(java.util.Locale.ROOT))
                .replace("*", "\\E.*\\Q"));
    }

    /** Loads persisted shimmer locations from disk. */
    public void load() {
        blocks.clear();
        chunks = Map.of();
        if (!storageFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(storageFile);
        for (String raw : yaml.getStringList("blocks")) {
            Location location = deserialize(raw);
            if (location != null) {
                blocks.add(location);
            }
        }
        mapChunks();
        surfaces.refreshAll();
    }

    /** Writes the current shimmer locations to disk. */
    public void save() {
        List<String> raw = new ArrayList<>(blocks.size());
        for (Location location : blocks) {
            raw.add(serialize(location));
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("blocks", raw);
        try {
            yaml.save(storageFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save shimmer blocks: " + e.getMessage());
        }
    }

    /** Marks water that is already in place, such as a spring's, without touching the blocks. */
    void addAll(Collection<Location> cells) {
        if (!blocks.addAll(cells)) {
            return;
        }
        mapChunks();
        save();
        cells.forEach(surfaces::refreshAround);
    }

    static long chunkKey(Location block) {
        return org.bukkit.Chunk.getChunkKey(block);
    }

    private void mapChunks() {
        Map<World, Set<Long>> found = new java.util.HashMap<>();
        for (Location block : blocks) {
            if (block.getWorld() != null) {
                found.computeIfAbsent(block.getWorld(), w -> new java.util.HashSet<>()).add(chunkKey(block));
            }
        }
        chunks = found;
    }

    boolean hasShimmer(org.bukkit.Chunk chunk) {
        return chunks.getOrDefault(chunk.getWorld(), Set.of()).contains(chunk.getChunkKey());
    }

    @Override
    public boolean addShimmer(Location location) {
        Location key = blockLocation(location);
        if (key == null) {
            return false;
        }
        key.getBlock().setType(material);
        if (blocks.add(key)) {
            mapChunks();
            save();
            surfaces.refreshAround(key);
            return true;
        }
        return false;
    }

    @Override
    public boolean removeShimmer(Location location) {
        Location key = blockLocation(location);
        if (key == null || !blocks.remove(key)) {
            return false;
        }
        key.getBlock().setType(Material.AIR);
        mapChunks();
        save();
        surfaces.refreshAround(key);
        return true;
    }

    @Override
    public boolean isShimmer(Location location) {
        Location key = blockLocation(location);
        return key != null && blocks.contains(key);
    }

    @Override
    public Collection<Location> shimmerBlocks() {
        List<Location> snapshot = new ArrayList<>(blocks.size());
        for (Location location : blocks) {
            snapshot.add(location.clone());
        }
        return List.copyOf(snapshot);
    }

    @Override
    public void applyLevitation(Player player) {
        player.addPotionEffect(new PotionEffect(
                PotionEffectType.LEVITATION, levitationDuration, levitationAmplifier));
    }

    private void startTickTask() {
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    public void stop() {
        surfaces.clearAll();
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    private void tick() {
        if (blocks.isEmpty()) {
            return;
        }
        if (++ticks % 5 == 0) {
            surfaces.sparkle();
        }
        for (var entry : chunks.entrySet()) {
            for (long chunk : entry.getValue()) {
                if (entry.getKey().isChunkLoaded((int) chunk, (int) (chunk >> 32))) {
                    tickItems(entry.getKey().getChunkAt((int) chunk, (int) (chunk >> 32)));
                }
            }
        }
    }

    private void tickItems(org.bukkit.Chunk chunk) {
            for (org.bukkit.entity.Entity entity : chunk.getEntities()) {
                if (!(entity instanceof Item itemEntity) || !itemEntity.isValid() || itemEntity.isDead() || !isShimmer(itemEntity.getLocation())) {
                    continue;
                }
                if (!settled(itemEntity) && dissolve(itemEntity)) {
                    continue;
                }
                Vector vel = itemEntity.getVelocity();
                vel.setY(0.3);
                itemEntity.setVelocity(vel);
            }
    }

    /**
     * Takes the item apart: crafted items into their ingredients (scaled by durability), items
     * without a recipe are washed of enchantments and trim. Returns false if shimmer has nothing
     * to do with it.
     */
    private boolean dissolve(Item itemEntity) {
        ItemStack stack = itemEntity.getItemStack();
        Uncraft uncraft = uncraft(stack);
        boolean magic = hasMagic(stack);
        // Another plugin's token (a class scroll) has nothing to take apart, but its plugin may change it.
        boolean token = uncraft == null && !magic && isToken(stack);
        if (uncraft == null && !magic && !token) {
            return false;
        }
        double durability = durabilityRatio(stack);
        List<ItemStack> drops = new ArrayList<>();
        ItemStack remainder;
        if (uncraft != null) {
            for (ItemStack ing : uncraft.ingredients()) {
                int amount = (int) Math.floor(durability * ing.getAmount() * uncraft.crafts());
                if (amount > 0) {
                    drops.add(ing.asQuantity(amount));
                }
            }
            int left = stack.getAmount() - uncraft.crafts() * uncraft.resultAmount();
            remainder = left > 0 ? stack.asQuantity(left) : null;
        } else {
            remainder = token ? stack.clone() : strip(stack);
        }
        ShimmerDissolveEvent event = new ShimmerDissolveEvent(itemEntity, stack.clone(), drops, remainder, durability);
        Bukkit.getPluginManager().callEvent(event);
        if (token && drops.isEmpty() && stack.equals(event.getRemainder())) {
            settle(itemEntity);
            return false;
        }

        Location top = findTopOfShimmerColumn(itemEntity.getLocation()).toCenterLocation();
        World world = itemEntity.getWorld();
        for (ItemStack drop : event.getDrops()) {
            if (drop != null && !drop.getType().isAir() && drop.getAmount() > 0) {
                settle(world.dropItem(top, drop));
            }
        }
        if (event.getRemainder() != null && !event.getRemainder().getType().isAir()) {
            settle(world.dropItem(top, event.getRemainder()));
        }
        itemEntity.remove();
        return true;
    }

    /** Whatever shimmer has already handled floats instead of coming apart again. */
    private void settle(Item item) {
        item.getPersistentDataContainer().set(settledKey, PersistentDataType.BYTE, (byte) 1);
    }

    private boolean settled(Item item) {
        return item.getPersistentDataContainer().has(settledKey, PersistentDataType.BYTE);
    }

    private static double durabilityRatio(ItemStack stack) {
        if (!(stack.getItemMeta() instanceof Damageable damageable)) {
            return 1.0;
        }
        int max = damageable.hasMaxDamage() ? damageable.getMaxDamage() : stack.getType().getMaxDurability();
        return max > 0 ? Math.clamp((double) (max - damageable.getDamage()) / max, 0.0, 1.0) : 1.0;
    }

    /** Enchantments other than curses, stored enchantments or an armor trim. */
    private static boolean hasMagic(ItemStack stack) {
        if (!stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta.getEnchants().keySet().stream().anyMatch(e -> !e.isCursed())) {
            return true;
        }
        if (meta instanceof EnchantmentStorageMeta stored
                && stored.getStoredEnchants().keySet().stream().anyMatch(e -> !e.isCursed())) {
            return true;
        }
        return meta instanceof ArmorMeta armor && armor.hasTrim();
    }

    /** A copy without its enchantments and trim. Curses cling. A washed-out enchanted book is a book again. */
    private static ItemStack strip(ItemStack stack) {
        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        for (Enchantment enchantment : List.copyOf(meta.getEnchants().keySet())) {
            if (!enchantment.isCursed()) {
                meta.removeEnchant(enchantment);
            }
        }
        if (meta instanceof EnchantmentStorageMeta stored) {
            for (Enchantment enchantment : List.copyOf(stored.getStoredEnchants().keySet())) {
                if (!enchantment.isCursed()) {
                    stored.removeStoredEnchant(enchantment);
                }
            }
            if (!stored.hasStoredEnchants() && copy.getType() == Material.ENCHANTED_BOOK) {
                return new ItemStack(Material.BOOK, copy.getAmount());
            }
        }
        if (meta instanceof ArmorMeta armor) {
            armor.setTrim(null);
        }
        copy.setItemMeta(meta);
        return copy;
    }

    /** Every recipe by what it makes, kept only while {@link #audit} runs. */
    private Map<Material, List<Recipe>> recipeIndex;

    /** The recipes for an item as good as new: the server finds none for a worn one. */
    private List<Recipe> recipesFor(ItemStack item) {
        if (recipeIndex != null) {
            return recipeIndex.getOrDefault(item.getType(), List.of());
        }
        ItemStack whole = item;
        if (item.hasItemMeta() && item.getItemMeta() instanceof Damageable damageable && damageable.hasDamage()) {
            damageable.setDamage(0);
            whole = item.clone();
            whole.setItemMeta(damageable);
        }
        return Bukkit.getRecipesFor(whole);
    }

    private static Map<Material, List<Recipe>> indexRecipes() {
        Map<Material, List<Recipe>> index = new java.util.EnumMap<>(Material.class);
        for (var it = Bukkit.recipeIterator(); it.hasNext(); ) {
            Recipe recipe = it.next();
            index.computeIfAbsent(recipe.getResult().getType(), type -> new ArrayList<>()).add(recipe);
        }
        return index;
    }

    record Uncraft(List<ItemStack> ingredients, int resultAmount, int crafts, Recipe recipe) {
    }

    /**
     * The recipe shimmer reverses: crafting and smithing before stonecutting, and only one whose
     * output fits in the stack. A recipe that makes 9 ingots from a block needs 9 ingots to give the
     * block back, so no recipe pair turns one item into more. See {@link #reversible} for the
     * recipes it never runs backwards.
     */
    Uncraft uncraft(ItemStack item) {
        String itemId = plugin.items().idOf(item);
        if (itemId == null && isToken(item)) {
            return null;
        }
        String name = itemId != null ? itemId : item.getType().name().toLowerCase(java.util.Locale.ROOT);
        for (java.util.regex.Pattern pattern : keepWhole) {
            if (pattern.matcher(name).matches()) return null;
        }
        List<Recipe> recipes = new ArrayList<>(recipesFor(item));
        // The stonecutter makes some things cheaper than crafting (4 cut copper from one block, not four)
        // and may give one more, so taking those apart would multiply blocks.
        if (itemId == null && recipes.stream().anyMatch(r -> r instanceof StonecuttingRecipe && r.getResult().getType() == item.getType())) {
            return null;
        }
        recipes.removeIf(recipe -> !reversible(recipe, item, itemId));
        recipes.sort(java.util.Comparator.comparingInt(r -> isCrafting(r) ? 0 : 1));
        for (Recipe recipe : recipes) {
            int resultAmount = Math.max(1, recipe.getResult().getAmount());
            if (resultAmount > item.getAmount()) {
                continue;
            }
            List<ItemStack> ingredients = getIngredients(recipe);
            if (ingredients == null) {
                continue;
            }
            Map<String, ItemStack> grouped = new java.util.LinkedHashMap<>();
            for (ItemStack ing : ingredients) {
                grouped.merge(getIngredientKey(ing), ing.clone(),
                        (a, b) -> a.asQuantity(a.getAmount() + b.getAmount()));
            }
            return new Uncraft(List.copyOf(grouped.values()), resultAmount, item.getAmount() / resultAmount, recipe);
        }
        return null;
    }

    /**
     * Whether shimmer may run the recipe backwards for this item. Never:
     * <ul>
     *   <li>furnace, smoker, blast furnace and campfire recipes: fire changes what a thing is, and
     *       vanilla smelts tools into a nugget, so one nugget would come back as a pickaxe and a
     *       diamond as diamond ore;</li>
     *   <li>a recipe for another item on the same base (a rose gold helmet is a golden helmet
     *       underneath, a blacksmith hammer is a brick);</li>
     *   <li>a recipe that uses its own result (two smithing templates from one would give seven
     *       diamonds back for a found template);</li>
     *   <li>a recipe that turns a custom material into a vanilla item (4 glass are no fulgurite);</li>
     *   <li>anything matched by {@code shimmer.never-reverse}, such as dyeing (blue wool would give
     *       blue dye and another wool, again and again).</li>
     * </ul>
     */
    private boolean reversible(Recipe recipe, ItemStack item, String itemId) {
        if (recipe instanceof CookingRecipe<?>) {
            return false;
        }
        ItemStack result = recipe.getResult();
        if (result.getType() != item.getType() || !java.util.Objects.equals(itemId, plugin.items().idOf(result))) {
            return false;
        }
        if (recipe instanceof org.bukkit.Keyed keyed) {
            String key = keyed.getKey().toString();
            for (java.util.regex.Pattern pattern : neverReverse) {
                if (pattern.matcher(key).matches()) return false;
            }
        }
        for (RecipeChoice choice : choices(recipe)) {
            if (choice == null) continue;
            if (choice.test(result.asOne())) return false;
            if (itemId == null && choice instanceof RecipeChoice.ExactChoice exact
                    && exact.getChoices().stream().anyMatch(c -> plugin.items().idOf(c) != null)) {
                return false;
            }
        }
        return true;
    }

    private static List<RecipeChoice> choices(Recipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) return new ArrayList<>(shaped.getChoiceMap().values());
        if (recipe instanceof ShapelessRecipe shapeless) return shapeless.getChoiceList();
        if (recipe instanceof StonecuttingRecipe cutting) return java.util.Collections.singletonList(cutting.getInputChoice());
        if (recipe instanceof org.bukkit.inventory.SmithingTransformRecipe t) return java.util.Arrays.asList(t.getTemplate(), t.getBase(), t.getAddition());
        return List.of();
    }

    /**
     * Writes what shimmer turns every item into, one line per item that comes apart, to
     * {@code shimmer-audit.txt}, for reviewing the recipes it reverses. Returns the file.
     */
    public File audit() throws IOException {
        recipeIndex = indexRecipes();
        try {
            return writeAudit();
        } finally {
            recipeIndex = null;
        }
    }

    @SuppressWarnings("deprecation")
    private File writeAudit() throws IOException {
        List<String> lines = new ArrayList<>();
        int floats = 0;
        for (Material material : Material.values()) {
            if (material.isLegacy() || material.isAir() || !material.isItem()) continue;
            if (!auditLine(lines, material.name().toLowerCase(java.util.Locale.ROOT), new ItemStack(material, material.getMaxStackSize()))) floats++;
        }
        for (String id : plugin.items().ids()) {
            ItemStack stack = plugin.items().create(id, 1);
            if (stack == null) continue;
            if (!auditLine(lines, "item:" + id, stack.asQuantity(stack.getMaxStackSize()))) floats++;
        }
        lines.addFirst("# What shimmer gives for each item: result x count <- ingredients [recipe]. "
                + lines.size() + " come apart, " + floats + " float back whole.");
        File file = new File(plugin.getDataFolder(), "shimmer-audit.txt");
        java.nio.file.Files.write(file.toPath(), lines);
        return file;
    }

    private boolean auditLine(List<String> lines, String name, ItemStack stack) {
        Uncraft uncraft = uncraft(stack);
        if (uncraft == null) return false;
        List<String> parts = new ArrayList<>();
        for (ItemStack ing : uncraft.ingredients()) {
            String id = plugin.items().idOf(ing);
            parts.add((id != null ? "item:" + id : ing.getType().name().toLowerCase(java.util.Locale.ROOT)) + " x" + ing.getAmount());
        }
        String key = uncraft.recipe() instanceof org.bukkit.Keyed keyed ? keyed.getKey().toString() : "?";
        lines.add(name + " x" + uncraft.resultAmount() + " <- " + String.join(", ", parts) + "  [" + key + "]");
        return true;
    }

    /** Another plugin's glinting token (Skills templates, class scrolls): paper only in name. */
    private static boolean isToken(ItemStack item) {
        if (!item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta.hasEnchantmentGlintOverride() && !meta.hasEnchants();
    }

    private static boolean isCrafting(Recipe recipe) {
        return recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe
                || recipe instanceof org.bukkit.inventory.SmithingTransformRecipe;
    }

    private List<ItemStack> getIngredients(Recipe recipe) {
        List<ItemStack> ingredients = new ArrayList<>();

        if (recipe instanceof ShapedRecipe shaped) {
            Map<Character, RecipeChoice> choiceMap = shaped.getChoiceMap();
            for (String row : shaped.getShape()) {
                for (char c : row.toCharArray()) {
                    RecipeChoice choice = choiceMap.get(c);
                    if (choice != null) {
                        ItemStack choiceItem = getChoiceItem(choice);
                        if (choiceItem != null) {
                            ingredients.add(choiceItem);
                        }
                    }
                }
            }
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            for (RecipeChoice choice : shapeless.getChoiceList()) {
                ItemStack choiceItem = getChoiceItem(choice);
                if (choiceItem != null) {
                    ingredients.add(choiceItem);
                }
            }
        } else if (recipe instanceof StonecuttingRecipe stonecutting) {
            RecipeChoice choice = stonecutting.getInputChoice();
            if (choice != null) {
                ItemStack choiceItem = getChoiceItem(choice);
                if (choiceItem != null) {
                    ingredients.add(choiceItem);
                }
            }
        } else if (recipe instanceof org.bukkit.inventory.SmithingTransformRecipe transform) {
            for (RecipeChoice choice : new RecipeChoice[] {transform.getTemplate(), transform.getBase(), transform.getAddition()}) {
                ItemStack choiceItem = choice == null ? null : getChoiceItem(choice);
                if (choiceItem != null) {
                    ingredients.add(choiceItem);
                }
            }
        }

        // A milk bucket or honey bottle left its bucket or bottle in the grid; only the contents went in.
        ingredients.removeIf(ShimmerService::leftContainer);
        return ingredients.isEmpty() ? null : ingredients;
    }

    @SuppressWarnings("deprecation")
    private static boolean leftContainer(ItemStack ingredient) {
        return ingredient.getType().getCraftingRemainingItem() != null;
    }

    private ItemStack getChoiceItem(RecipeChoice choice) {
        if (choice instanceof RecipeChoice.MaterialChoice mc) {
            if (!mc.getChoices().isEmpty()) {
                return new ItemStack(mc.getChoices().get(0));
            }
        } else if (choice instanceof RecipeChoice.ExactChoice ec) {
            if (!ec.getChoices().isEmpty()) {
                return ec.getChoices().get(0).clone();
            }
        }
        return null;
    }

    private String getIngredientKey(ItemStack item) {
        String id = plugin.items().idOf(item);
        if (id != null) {
            return "custom:" + id;
        }
        return "vanilla:" + item.getType().name();
    }

    private Location findTopOfShimmerColumn(Location start) {
        Location current = start.clone();
        World world = current.getWorld();
        if (world == null) {
            return current;
        }
        int maxHeight = world.getMaxHeight();
        while (isShimmer(current) && current.getY() < maxHeight) {
            current.add(0, 1, 0);
        }
        return current;
    }

    /** Normalizes a location to its integer block position (yaw/pitch cleared). */
    private static Location blockLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        return location.getBlock().getLocation();
    }

    private static String serialize(Location location) {
        return location.getWorld().getUID()
                + ";" + location.getBlockX()
                + ";" + location.getBlockY()
                + ";" + location.getBlockZ();
    }

    private static Location deserialize(String raw) {
        String[] parts = raw.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            World world = Bukkit.getWorld(UUID.fromString(parts[0]));
            if (world == null) {
                return null;
            }
            return new Location(world,
                    Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
