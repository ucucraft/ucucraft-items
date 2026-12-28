package net.ucucraft.fishing;

import net.ucucraft.fishing.bottle.Bottles;
import net.ucucraft.fishing.catching.Catches;
import net.ucucraft.fishing.catching.FishingListener;
import net.ucucraft.fishing.catching.Reels;
import net.ucucraft.fishing.command.FishCommand;
import net.ucucraft.fishing.config.Settings;
import net.ucucraft.fishing.data.Coffers;
import net.ucucraft.fishing.data.Journals;
import net.ucucraft.fishing.data.Records;
import net.ucucraft.fishing.data.StockStore;
import net.ucucraft.fishing.hook.ClimateHook;
import net.ucucraft.fishing.hook.CountriesHook;
import net.ucucraft.fishing.hook.ItemsHook;
import net.ucucraft.fishing.hook.WeatherHook;
import net.ucucraft.fishing.item.FishItems;
import net.ucucraft.fishing.item.ItemRules;
import net.ucucraft.fishing.item.TreasureRoller;
import net.ucucraft.fishing.menu.JournalMenu;
import net.ucucraft.fishing.model.Bait;
import net.ucucraft.fishing.model.CatchTable;
import net.ucucraft.fishing.model.FishKind;
import net.ucucraft.fishing.model.Rod;
import net.ucucraft.fishing.world.WaterReader;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FishingPlugin extends JavaPlugin implements Listener {

    private static final List<String> FILES = List.of("config.yml", "fish.yml", "gear.yml", "treasure.yml");

    private final Lang lang = new Lang(this);
    private final ItemsHook items = new ItemsHook();
    private final CountriesHook countries = new CountriesHook();
    private final ClimateHook climate = new ClimateHook();
    private final WeatherHook weather = new WeatherHook();
    private final StockStore stocks = new StockStore(this);
    private final Records records = new Records(this);
    private final Journals journals = new Journals(this);
    private final Coffers coffers = new Coffers(this);
    private Settings settings;
    private CatchTable table;
    private final Map<String, FishKind> kindById = new LinkedHashMap<>();
    private final Map<String, FishKind> kindByItem = new HashMap<>();
    private final Map<Material, FishKind> kindByMaterial = new HashMap<>();
    private FishItems fishItems;
    private TreasureRoller treasure;
    private WaterReader water;
    private Reels reels;
    private Catches catches;
    private Bottles bottles;
    private JournalMenu journalMenu;
    private BukkitTask saveTask;

    @Override
    public void onEnable() {
        if (!items.available()) {
            getLogger().severe("UcucraftItems is missing or too old (no CustomItems service). Fishing is disabled.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        fishItems = new FishItems(this);
        treasure = new TreasureRoller(this);
        water = new WaterReader(this);
        catches = new Catches(this);
        reels = new Reels(this);
        bottles = new Bottles(this);
        journalMenu = new JournalMenu(this);
        reload();
        stocks.load();
        records.load();
        coffers.load();

        var pm = getServer().getPluginManager();
        pm.registerEvents(this, this);
        pm.registerEvents(new FishingListener(this), this);
        pm.registerEvents(reels, this);
        pm.registerEvents(bottles, this);
        pm.registerEvents(new ItemRules(this), this);
        pm.registerEvents(journalMenu, this);
        FishCommand command = new FishCommand(this);
        getCommand("fish").setExecutor(command);
        getCommand("fish").setTabCompleter(command);
        bottles.start();
    }

    @Override
    public void onDisable() {
        if (reels != null) reels.cancelAll();
        if (bottles != null) bottles.stop();
        if (saveTask != null) saveTask.cancel();
        saveAll();
    }

    /** Reloads every file. Returns the number of fish kinds loaded. */
    public int reload() {
        for (String file : FILES) {
            if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
        }
        reloadConfig();
        List<String> warnings = new ArrayList<>();
        settings = Settings.parse(getConfig(), yaml("fish.yml"), yaml("gear.yml"), yaml("treasure.yml"), warnings::add);
        lang.load(settings.language());

        kindById.clear();
        kindByItem.clear();
        kindByMaterial.clear();
        List<FishKind> usable = new ArrayList<>();
        for (FishKind kind : settings.fish()) {
            if (kind.item() != null && !items.exists(kind.item())) {
                warnings.add("fish.yml " + kind.id() + ": UcucraftItems has no item '" + kind.item() + "'");
                continue;
            }
            Material material = kind.material() == null ? null : Material.matchMaterial(kind.material());
            if (kind.item() == null && material == null) {
                warnings.add("fish.yml " + kind.id() + ": unknown material " + kind.material());
                continue;
            }
            usable.add(kind);
            kindById.put(kind.id(), kind);
            if (kind.item() != null) kindByItem.put(kind.item(), kind);
            else kindByMaterial.put(material, kind);
        }
        for (Rod rod : settings.rods().values()) {
            if (!rod.id().equals("vanilla") && !items.exists(rod.id())) warnings.add("gear.yml rods: UcucraftItems has no item '" + rod.id() + "'");
        }
        for (Bait bait : settings.bait().values()) {
            if (bait.item() != null && !items.exists(bait.item())) warnings.add("gear.yml bait." + bait.id() + ": UcucraftItems has no item '" + bait.item() + "'");
            if (bait.fish() != null && !kindById.containsKey(bait.fish())) warnings.add("gear.yml bait." + bait.id() + ": no fish kind '" + bait.fish() + "'");
        }
        warnings.forEach(getLogger()::warning);
        table = new CatchTable(usable, settings.catching().luckPerTier(), settings.stocks().rarityExponent());

        if (saveTask != null) saveTask.cancel();
        long period = settings.saveMinutes() * 1200L;
        saveTask = getServer().getScheduler().runTaskTimer(this, this::saveAll, period, period);
        return usable.size();
    }

    private YamlConfiguration yaml(String name) {
        return YamlConfiguration.loadConfiguration(new File(getDataFolder(), name));
    }

    public void saveAll() {
        stocks.save();
        records.save();
        journals.saveAll();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        journals.unload(event.getPlayer().getUniqueId());
    }

    /** The rod's stats, or null when the stack is not a rod. Unknown custom rods count as plain. */
    public Rod rodOf(ItemStack stack) {
        if (stack == null || stack.getType() != Material.FISHING_ROD) return null;
        String id = items.idOf(stack);
        Rod rod = id == null ? null : settings.rods().get(id);
        return rod != null ? rod : settings.rods().getOrDefault("vanilla", Rod.PLAIN);
    }

    /** The rod as it is in this player's hands: other plugins (a Fisher's skills) may change its numbers. */
    public Rod tuned(org.bukkit.entity.Player player, Rod rod) {
        var e = new net.ucucraft.items.api.RodTuneEvent(player, rod.line(), rod.zone(), rod.lure(), rod.luck(), rod.sizeBonus());
        getServer().getPluginManager().callEvent(e);
        return new Rod(rod.id(), rod.era(), e.getLine(), Math.clamp(e.getZone(), 0.05, 0.8), rod.reel(), Math.max(0.05, e.getLure()), e.getLuck(), e.getSizeBonus());
    }

    /** The bait this stack is, or null. */
    public Bait baitOf(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String id = items.idOf(stack);
        FishKind kind = fishItems.kindOf(stack);
        for (Bait bait : settings.bait().values()) {
            if (bait.item() != null && bait.item().equals(id)) return bait;
            if (bait.fish() != null && kind != null && bait.fish().equals(kind.id())) return bait;
            if (bait.material() != null && id == null && bait.material().equals(stack.getType().name())) return bait;
        }
        return null;
    }

    /** Items IDs that are fishing tools and must not be crafted or smelted as their base material. */
    public Set<String> guardedItems() {
        Set<String> out = new java.util.HashSet<>(Set.of("message_bottle", "sea_chart"));
        for (Bait bait : settings.bait().values()) if (bait.item() != null) out.add(bait.item());
        return out;
    }

    public FishKind kind(String id) {
        return kindById.get(id);
    }

    public FishKind kindByItem(String itemId) {
        return itemId == null ? null : kindByItem.get(itemId);
    }

    public FishKind kindByMaterial(Material material) {
        return kindByMaterial.get(material);
    }

    public Lang lang() { return lang; }
    public Settings settings() { return settings; }
    public CatchTable table() { return table; }
    public ItemsHook items() { return items; }
    public CountriesHook countries() { return countries; }
    public ClimateHook climate() { return climate; }
    public WeatherHook weather() { return weather; }
    public StockStore stocks() { return stocks; }
    public Records records() { return records; }
    public Journals journals() { return journals; }
    public Coffers coffers() { return coffers; }
    public FishItems fishItems() { return fishItems; }
    public TreasureRoller treasure() { return treasure; }
    public WaterReader water() { return water; }
    public Reels reels() { return reels; }
    public Catches catches() { return catches; }
    public JournalMenu journalMenu() { return journalMenu; }
}
