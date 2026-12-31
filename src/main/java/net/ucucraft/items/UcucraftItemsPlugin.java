package net.ucucraft.items;

import net.ucucraft.items.armor.ArmorListener;
import net.ucucraft.items.armor.ArmorService;
import net.ucucraft.items.armor.ArmorTiers;
import net.ucucraft.items.command.ItemsCommand;
import net.ucucraft.items.config.Lang;
import net.ucucraft.items.item.ItemFactory;
import net.ucucraft.items.pack.PackGenerator;
import net.ucucraft.items.pack.PackHost;
import net.ucucraft.items.api.CustomItems;
import net.ucucraft.items.api.ShimmerApi;
import net.ucucraft.items.api.EnderstoneOres;
import net.ucucraft.items.ore.OreBlocks;
import net.ucucraft.items.recipe.RecipeManager;
import net.ucucraft.items.recipe.HammerCrafting;
import net.ucucraft.items.shimmer.ShimmerListener;
import net.ucucraft.items.shimmer.ShimmerService;
import net.ucucraft.items.util.Keys;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class UcucraftItemsPlugin extends JavaPlugin {

    private Keys keys;
    private Lang lang;
    private ItemFactory items;
    private ArmorTiers armorTiers;
    private ArmorService armorService;
    private RecipeManager recipes;
    private ShimmerService shimmer;
    private PackGenerator pack;
    private PackHost packHost;
    private BukkitTask setBonusTask;
    private net.ucucraft.items.wardrobe.Wardrobe wardrobe;
    private net.ucucraft.items.gadget.Gadgets gadgets;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.keys = new Keys(this);
        this.lang = new Lang(this);
        this.items = new ItemFactory(this, keys);
        this.armorTiers = new ArmorTiers(this, items);
        this.armorService = new ArmorService(this, keys, armorTiers);
        this.recipes = new RecipeManager(this, items, armorService);
        this.shimmer = new ShimmerService(this);
        this.packHost = new PackHost(this);
        this.wardrobe = new net.ucucraft.items.wardrobe.Wardrobe(this, items, lang);

        reloadEverything();
        shimmer.load();

        OreBlocks ores = new OreBlocks(this, items);
        getServer().getPluginManager().registerEvents(ores, this);
        ores.relightLoaded();
        getServer().getServicesManager().register(EnderstoneOres.class, ores, this, ServicePriority.Normal);
        var stonecutter = new net.ucucraft.items.recipe.Stonecutter(this);
        stonecutter.registerWood();
        getServer().getPluginManager().registerEvents(stonecutter, this);
        getServer().getPluginManager().registerEvents(new HammerCrafting(items), this);
        getServer().getPluginManager().registerEvents(new net.ucucraft.items.item.ToolUpdates(items), this);
        getServer().getPluginManager().registerEvents(new net.ucucraft.items.recipe.IngredientGuard(this, items), this);
        getServer().getPluginManager().registerEvents(new net.ucucraft.items.recipe.MachineGuard(this, items), this);
        getServer().getPluginManager().registerEvents(new ArmorListener(this, armorService), this);
        var gliders = new net.ucucraft.items.glider.GliderListener(items, lang);
        getServer().getPluginManager().registerEvents(gliders, this);
        Bukkit.getScheduler().runTaskTimer(this, gliders::tick, 1, 1);
        gadgets = new net.ucucraft.items.gadget.Gadgets(this, items, lang);
        getServer().getPluginManager().registerEvents(gadgets, this);
        Bukkit.getScheduler().runTaskTimer(this, gadgets::tick, 5, 5);
        getServer().getPluginManager().registerEvents(new ShimmerListener(this, shimmer), this);
        getServer().getPluginManager().registerEvents(shimmer.surfaces(), this);
        getServer().getPluginManager().registerEvents(shimmer.springs(), this);
        // Countries, asked about claims and eras, may start after Items.
        Bukkit.getScheduler().runTask(this, () -> shimmer.startSprings());
        getServer().getServicesManager().register(ShimmerApi.class, shimmer, this, ServicePriority.Normal);
        getServer().getServicesManager().register(net.ucucraft.items.api.ItemsApi.class, items, this, ServicePriority.Normal);
        getServer().getServicesManager().register(CustomItems.class, new CustomItems() {
            @Override
            public ItemStack create(String id) {
                return createItem(id);
            }

            @Override
            public String idOf(ItemStack item) {
                return items.idOf(item);
            }

            @Override
            public java.util.Set<String> ids() {
                return java.util.Set.copyOf(items.ids());
            }
        }, this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(new net.ucucraft.items.item.HarpoonListener(items), this);
        getServer().getPluginManager().registerEvents(wardrobe, this);
        Bukkit.getScheduler().runTaskTimer(this, wardrobe::tick, 100, 100);
        var wardrobeMenu = new net.ucucraft.items.wardrobe.WardrobeMenu(this, wardrobe, lang);
        getServer().getPluginManager().registerEvents(wardrobeMenu, this);
        getCommand("wardrobe").setExecutor(wardrobeMenu);
        getServer().getPluginManager().registerEvents(packHost, this);
        publishPack();
        ItemsCommand command = new ItemsCommand(this);
        getCommand("items").setExecutor(command);
        getCommand("items").setTabCompleter(command);
    }

    @Override
    public void onDisable() {
        if (gadgets != null) {
            gadgets.stop();
        }
        if (packHost != null) {
            packHost.stop();
        }
        if (recipes != null) {
            recipes.unregister();
        }
        if (shimmer != null) {
            shimmer.stop();
            shimmer.save();
        }
        if (setBonusTask != null) {
            setBonusTask.cancel();
        }
    }

    public void reloadEverything() {
        reloadConfig();
        FileConfiguration config = getConfig();

        // The item and recipe loaders enumerate local keys. Include definitions added since an
        // install was created; a recipe is switched off with enabled: false, not by deleting it.
        var additions = new java.util.ArrayList<String>();
        if (config.getDefaults() != null) {
            for (String section : java.util.List.of("items", "recipes")) {
                var defaults = config.getDefaults().getConfigurationSection(section);
                if (defaults != null) {
                    for (String id : defaults.getKeys(false)) additions.add(section + "." + id);
                }
            }
        }
        for (String path : additions) {
            if (!config.contains(path, true) && config.getDefaults() != null) {
                config.set(path, config.getDefaults().getConfigurationSection(path));
            }
        }
        lang.load(config.getString("language", "en"));
        items.load(config.getConfigurationSection("items"), lang);
        wardrobe.load(config.getString("resource-pack.namespace", "ucucraft"));
        armorTiers.load(config.getConfigurationSection("armor.tiers"));
        armorService.configure(config.getConfigurationSection("armor"));
        recipes.register(config.getConfigurationSection("recipes"));
        shimmer.configure(config.getConfigurationSection("shimmer"));

        String namespace = config.getString("resource-pack.namespace", "ucucraft");
        this.pack = new PackGenerator(this, namespace, items.defs());
        packHost.configure(config.getConfigurationSection("resource-pack"));

        startSetBonusTask(config.getInt("armor.set-bonus.apply-interval-ticks", 40));
    }

    private void startSetBonusTask(int intervalTicks) {
        if (setBonusTask != null) {
            setBonusTask.cancel();
        }
        long interval = Math.max(1, intervalTicks);
        setBonusTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                armorService.refreshSetEffects(player);
            }
        }, interval, interval);
    }

    /** Builds a custom item and stamps armor stats where applicable. */
    public ItemStack createItem(String id) {
        ItemStack item = items.build(id);
        if (item != null) {
            armorService.stamp(item);
        }
        return item;
    }

    public Lang lang() {
        return lang;
    }

    public net.ucucraft.items.wardrobe.Wardrobe wardrobe() {
        return wardrobe;
    }

    public ItemFactory items() {
        return items;
    }

    /** Public shimmer API, also available via the Bukkit services manager. */
    public ShimmerService shimmerService() {
        return shimmer;
    }

    public ShimmerApi shimmer() {
        return shimmer;
    }

    public PackGenerator pack() {
        return pack;
    }

    public PackHost packHost() {
        return packHost;
    }

    /** Builds the resource pack from the textures folder and serves it to players. */
    private void publishPack() {
        try {
            packHost.publish(pack.generate());
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.WARNING, "Could not build the resource pack", e);
        }
    }
}
