# UcucraftItems

Custom ores, rose-gold equipment, profession tools, and resource-pack generation for Paper. Requires Paper 26.4 and Java 25. Items also provides Enderstone ore definitions for the Blight in Weather and the blacksmith hammer used by Skills.

This repository also holds [UCUCraft Fishing](fishing/README.md) in `fishing/`: a separate plugin with its own jar, built from that folder.

## Features

- **Rose Gold** — craft a *Raw Rose Gold Alloy* from raw iron + raw gold + raw
  copper (shapeless), then smelt it into a *Rose Gold Ingot*. Ingots craft a full
  rose gold armor set that sits between iron and diamond (higher armor, with
  toughness), and with sticks a sword, spear, axe, pickaxe, shovel and hoe. They ride on the iron tools, so
  they harvest what iron does, but dig faster (7; iron 6, diamond 8), last 750 uses (250, 1561) and hit a
  little harder. An anvil mends them with gold ingots.
- **Lockpick** — a simple custom item with its own texture and recipe.
- **Wings** — six pairs worn in the chest slot like an elytra, on the same physics, but nothing pushes
  them (`boost: false`): a firework rocket does nothing and stays in hand, and a riptide trident won't
  launch the wearer. They only glide down from wherever you jump. Each is crafted from one mob family's
  drops (ucucraft-mobs/docs/DROPS.md), and UcucraftWeather folds some in the weather that beats them
  (its `gear.wings`). All repair with phantom membrane.

  | Wings | Recipe | Folds in | Durability |
  |---|---|---|---|
  | Hang Glider | 4 `harpy_plume` (Cliff Harpy), 2 leather, 2 sticks | nothing | 432 |
  | Wasp Wings | 4 `silk_cocoon`, 1 `wasp_stinger` | rain, snow, storms | 216 |
  | Dusk Wings | 6 phantom membrane, 1 `eclipse_shard` | daylight under open sky | 432 |
  | Ember Wings | 4 `salamander_skin`, 2 `flame_essence`, 1 `imp_horn` | cold, snow, blizzards | 432 |
  | Rime Wings | 6 `rime_crystal`, 1 `frost_essence` | heat | 324 |
  | Tempest Wings | 4 `harpy_plume`, 2 `gale_essence`, 1 `aurora_shard`, 1 `herald_sigil` | nothing | 432 |

  Tempest Wings, the rarest pair, also flap, as in Terraria: hold jump in the air to climb for a charge of
  24 ticks (`flight` in config). Landing refills the charge. Spending all of it rests them for 10 seconds,
  shown as a sweep over the wings and a meter on the action bar.
- **Tools from mob drops** — nine tools, each with two uses and made only from what custom mobs drop
  (`gadgets` in config; code in `gadget/Gadgets`):

  | Tool | First use | Second use |
  |---|---|---|
  | Venom Dagger | The first cut poisons | A cut into a poisoned enemy bursts the venom |
  | Golem Gauntlet | Right-click slams the ground and throws monsters up | In hand, nothing knocks you back |
  | Gale Horn | Right-click blows monsters and their arrows away | Sneaking, you leap and float down |
  | Frost Lantern | Water freezes under your feet | Monsters close to you slow down |
  | Ember Charm | Raw ore you mine comes out smelted | Fire goes out, and lava waits a few seconds |
  | Tide Pearl | Underwater, breathe and swim fast | On land, put out fires and scald creatures of fire |
  | Miner's Lamp | Right-click outlines ores through rock | Sneaking, it outlines monsters |
  | Bloom Staff | Right-click a field to grow it | Sneaking, it heals people and animals |
  | War Banner (behaviour in Mobs) | Right-click rallies your country | Sneaking at home, it calls an invasion and is used up |

  Two more act on a country and are handled by Countries: the **Border Stone** (five recipes: earth, sea,
  sky, war and fire) raises its chunk limit, or sneaking shows the borders nearby, and the **Path
  Charter** (trial keys and a herald's sigil, or sculk ichor) lets the leader change the path, or
  sneaking only takes the branch picks back.
- **Stonecutter** — also cuts logs, bark and planks (planks, stairs, slabs, fences, buttons, sticks,
  stripped wood; `stonecutter.wood`), and every cut has a 20% chance of one more of the result
  (`stonecutter.bonus-chance`).
- **Shimmer** — a Shimmer Bucket (shimmer and a bucket) pours a still pool block that does not
  spread. Anyone who falls or walks into it gets Levitation and is lifted out. A bucket scoops it
  back up. Underneath it is water (`shimmer.material`), so items float and players swim. Item displays
  lay a glowing, animated pink-lilac-blue sheet over every open face of a pool, and pastel glints rise
  from the surface (`shimmer.surface`, `shimmer.sparkle-chance`). The displays aren't saved: they are
  rebuilt when a chunk with shimmer loads. The sheet is drawn by `shimmer_surface()` in ucucraft-mobs
  `art/sprites.py`. Items thrown in:
  - **come apart into their ingredients**, scaled by remaining durability. Anything the
    stonecutter makes floats back whole, since it may give more than crafting costs. A recipe counts
    only when the stack holds its whole output:
    one iron ingot gives 9 nuggets, never the iron block that 9 ingots come from. A stack that
    doesn't divide evenly gives the extra back whole. Shimmer never runs backwards a furnace recipe
    (vanilla smelts a pickaxe into one nugget, and a diamond would come back as ore), a recipe for
    another item on the same base (a rose gold helmet is a golden helmet underneath), a recipe that
    uses its own result (smithing templates), a custom material turned into a vanilla item, or
    anything in `shimmer.never-reverse` (dyeing, by default). Items in `shimmer.keep-whole` (dyes,
    by default) always float back. Bottles and buckets that stay in the grid aren't given back.
    `/items shimmer-audit` writes what every item turns into to `shimmer-audit.txt`;
  - **without a recipe** (a trident, an enchanted book) are washed of their enchantments and trim and
    float back up. Curses stay. A washed enchanted book becomes a book;
  - lose their enchantments, trims and Skills runes either way. Nothing
    comes back for them;
  - class scrolls turn into the next class's scroll (Skills);
  - that shimmer has dropped float instead of coming apart again.

  **Shimmer springs** (`shimmer.springs`) are small pools in the open, one in each of eight regions, that
  never run dry. Each is dug once at the flattest dry, unclaimed spot within 10 blocks of its configured
  point and kept in `springs.yml`; `/items springs` lists them. Nobody can break, build over, drain or
  freeze one, explosions pass it by, and missing water returns when its chunk loads. Anyone may swim or
  throw items in. Filling a bucket needs a country in `springs.era` (Diamond Age) and works once a day per
  player; without Countries only the daily limit applies.

  Shimmer fires `ShimmerDissolveEvent` before it drops anything, so other plugins can change the drops.
- **Season and weather items** — 22 items drawn with the mob art kit and dropped by
  mobs (UCUCraft Mobs) and weather events (UCUCraft Weather), which also give them
  their effects:
  - worn: Christmas Hat, Straw Hat, Fur Hood (drawn on the head by their item model),
    Fur Coat, Linen Shirt, Snowshoes, Hobnail Boots, Ice Skates (own armour layers);
  - held: Thermometer, Storm Glass, Weather Vane, Waterskin, Hand Warmer, Umbrella,
    Farmer's Almanac, Frost Cloth;
  - finds: Aurora Shard, Eclipse Shard, Fulgurite, Meteoric Iron, Pumice, Obsidian Glass.

  Names and lore are in `lang/<language>.yml` under `item-names` and `item-lore`. They
  ride on vanilla materials (a straw hat is a leather helmet, a thermometer a stick), so
  only this plugin's recipes take a custom item, and only where the recipe names it by id.
  A recipe slot that asks for `STICK` does not take a thermometer. Furnaces, brewing stands,
  cartography tables and villagers refuse custom items too. Items with `vanilla-uses: true`
  (the fish) are exempt.
- **Mob drop materials** — 40 materials that UCUCraft Mobs drops by habitat, cave,
  event and creature ([design](../ucucraft-mobs/docs/DROPS.md)), drawn in
  `art/inventory.py` there. Each turns into something the eras and classes already use:

  | Material | Turns into |
  |---|---|
  | Beeswax | 2 candles with string; waxes copper |
  | Oak Gall | 2 ink sacs with a potion |
  | Birch Tar, Pine Pitch, Peat Brick | Fuel for 6, 4 and 8 items; tar and pitch make 8 and 6 torches |
  | Gale Feather, Vine Fang, Shark Tooth | 8, 4 and 4 arrows |
  | Rime Crystal, Tusk Ivory, Fulgurite | 4 packed ice, a bone block, 4 glass |
  | Ochre | 2 orange dye, or 8 terracotta into orange terracotta |
  | Silk Cocoon, Geode Core | 4 string, 6 amethyst shards |
  | Brass Fitting | Compass (4 and redstone), spyglass (2 and an amethyst shard), lockpick (with an iron nugget) |
  | Saltpeter, Sulfur | Saltpeter, sulfur and charcoal make 3 gunpowder; sulfur, coal and gunpowder make 3 fire charges |
  | Lumen Spores, Sea Glass, Fault Crystal | 2 glow lichen, 4 cyan glass panes, 4 quartz |
  | Salamander Skin, Newt Hide | Leather in a smoker |
  | Spore Sac, Antlion Mandible, Bloom Essence | 4, 4 and 8 bone meal; a mandible smelts into 2 iron nuggets |
  | Borer Plate | Turtle shell from 5 |
  | Imp Horn, Gale Essence | 2 fire charges with coal, 4 wind charges |

  Sculk Ichor, Blood Garnet, Sun Salt, Golem Core, Cave Pearl, Wasp Stinger, Harpy Plume,
  the Frost, Flame and Tide essences, Herald Sigil, Ambergris and Serpent Scale have no recipe
  yet. They are meant for Skills catalysts, Farming dishes and Countries era payments.
- **Farm and kitchen** — seeds, harvests and dishes for UCUCraft Farming, which grows
  them, with every crop's four growth-stage models (`crop_<crop>_<stage>`) in the bundled pack:
  - seeds for rice, corn, tomato, chili, barley, flax and lettuce; cuttings, seedlings and
    runners for grapes, tea, coffee, cranberries and cloudberries;
  - harvests: corn, tomato, chili, lettuce, grapes and both berries are edible raw; rice,
    tea leaves, coffee beans, barley and flax are for cooking;
  - dishes: Rice Bowl, Chili Stew, Garden Salad, Roasted Corn (furnace), Hot Tea, Iced Tea
    and Coffee (Speed and Haste for 90 s). Bowls and bottles come back when eaten; barley
    crafts into bread and flax into a Linen Shirt.

  Food values are under each item's `food:` (nutrition, saturation, eat time, drink, the
  item left behind and effects), and UCUCraft Weather makes the hot and cold dishes warm or
  cool you.
- **Wardrobe and cosmetics** — 115 hats and 114 coats, one per piece a UCUCraft Mobs mob wears,
  dropped by the mob that wears it (ucucraft-mobs/docs/DROPS.md). Right-click one to wear it: other
  players see it where your helmet or chestplate would be, while your real armour keeps protecting you.
  Each player has a head slot and a body slot, kept on the player, so worn pieces never drop on death.
  `/wardrobe` shows both slots, a show/hide toggle for each and a preview: the game always draws you
  in your real armour, so the preview puts a mannequin of you, as others see you, in front of you for
  8 seconds, seen only by you. An elytra or wings show over a coat, and an invisible wearer's hat
  and coat disappear too (real armour stays visible, as in vanilla). The Crown goes in the head slot too, for the
  leader of a country only (`wardrobe: leader` on the item in config); it gives no boosts. Names read "Harvest Warden Hat" in English and "Капелюх · Harvest Warden" in Ukrainian.
- **Armor revamp** — armor values are rebalanced into an explicit progression and
  vanilla pieces are overwritten the moment they are worn:

  | Tier       | Helmet | Chest | Legs | Boots | Total | Full-set bonus |
  |------------|:------:|:-----:|:----:|:-----:|:-----:|----------------|
  | Leather    | 1 | 2 | 1 | 1 | **5**  | Speed |
  | Copper     | 2 | 3 | 2 | 1 | **8**  | — |
  | Chainmail  | 2 | 4 | 3 | 2 | **11** | — |
  | Iron       | 2 | 6 | 5 | 2 | **15** | — |
  | Rose Gold  | 3 | 6 | 5 | 3 | **17** (+toughness) | — |

  Vanilla **gold** armor keeps its normal armor values but grants a **Haste +
  Speed** full-set bonus. Diamond and netherite are left fully vanilla (no tier,
  no bonus). Chainmail is now craftable from iron ingots + nuggets.

## Building

Requires JDK 25. Uses the Paper `26.4.build.61-alpha` API.

```sh
gradle build          # or ./gradlew build
```

The jar lands in `build/libs/ucucraft-items-0.9.0.jar`. Drop it in `plugins/`.

> On Windows with a non-ASCII path, the `gradlew` launcher can fail to locate the
> wrapper jar — use the installed `gradle` instead.

## Commands

`/items` is admin only.

| Command | What it does |
|---|---|
| `/items help` | List the commands. Also shown with no arguments. |
| `/items give <item> [player] [amount]` | Give a custom item. |
| `/items pack` | Generate the resource pack (`plugins/UcucraftItems/UcucraftItems-Pack.zip`) and resend it to everyone online. |
| `/items shimmer-audit` | Write what shimmer turns every item into to `plugins/UcucraftItems/shimmer-audit.txt`. |
| `/items reload` | Reload config, language, recipes and armor tiers. |
| `/wardrobe` | Open your wardrobe: your worn hat and coat, a show/hide toggle for each and a preview. |
| `/wardrobe preview` | Show yourself as others see you, for 8 seconds. |

Custom item ids: `rose_gold_alloy`, `rose_gold_ingot`, `lockpick`, `hang_glider`, `wasp_wings`, `dusk_wings`, `ember_wings`, `rime_wings`, `tempest_wings`,
`rose_gold_helmet`, `rose_gold_chestplate`, `rose_gold_leggings`,
`rose_gold_boots`, `rose_gold_sword`, `rose_gold_spear`, `rose_gold_axe`, `rose_gold_pickaxe`, `rose_gold_shovel`, `rose_gold_hoe`, plus the fishing items below, and `hat_<mob>` and `coat_<mob>` for the cosmetics
(listed in `cosmetics.yml`).

## Permissions

| Permission | Default | Grants |
|---|---|---|
| `ucucraft.items.admin` | op | Every `/items` command. |
| `ucucraft.items.use` | everyone | `/wardrobe`. |

## Messages

Chat replies use the `[Items]` prefix in rose gold. Items sends nothing to the action bar, boss bar or titles. It follows the [plugin conventions](https://github.com/ucucraft/ucucraft-map/blob/main/CONVENTIONS.md) with no exceptions.

## Configuration

- `config.yml` — item definitions, recipes, and armor tiers. Base
  materials, models, recipe shapes, armor values and set effects are all editable.
  After changing armor numbers, bump `armor.stamp-version` to re-stamp worn gear.
- `cosmetics.yml` (in the jar) — the cosmetics, written with their models by `art/cosmetics.py` in
  ucucraft-mobs. Their names come from `cosmetic-name` and `cosmetic-pieces` in the language files.
- `lang/en.yml`, `lang/uk.yml` — messages and the chat prefix (MiniMessage). Select one with
  `language:` in `config.yml`. New keys are added to an existing file on startup; edited
  values are kept.

## Resource pack

All the art comes ready-made in the jar (`pack/files.txt` lists it), exported by `art/items.py` in
ucucraft-mobs:

- the original items on the game's own textures (`art/sprites.py`), with nothing of Mojang's copied:
  the rose gold set is the vanilla iron ingot, raw iron and iron armour (icons and as worn) tinted rose;
  the blacksmith hammer is the iron pickaxe's handle under an iron head in the pickaxe's colours; the
  shimmer bucket is the vanilla bucket with shimmer inside; the Enderstone ores are vanilla end stone
  with each vanilla ore's veins on it. Lockpick and shimmer are 16×16 pixel sprites drawn in the same
  manner. All of these follow a player's own resource packs;
- the six pairs of wings (`art/wings.py`): one painted 10×20 wing card each, cut into the elytra's
  wings equipment texture and built into the 3D piece that renders the 32×32 icon, like the worn clothes;
- the 32 fish, each a diagonal 16×16 sprite (`art/fish.py`);
- 16×16 sprites for drops, seeds, produce, dishes, weather materials, fishing gear and equipment
  (`art/inventory.py`). Hats and handheld props switch to their 3D models outside the inventory.
  Clothing keeps its worn layers and plants keep their 3D growth stages.

To use your own art, put a PNG in `plugins/UcucraftItems/textures/` at the path the pack uses under
`assets/ucucraft/textures/` (for example `item/rice_seeds.png` or `item/gui/straw_hat.png`) and run
`/items pack`. A file there replaces the bundled one. The pack moves old generated placeholders to
`textures/old-placeholders/`. It identifies the original item placeholders by hash and the fishing
placeholders by matching their pixels, so hand-edited overrides stay in place.

The plugin delivers the pack itself. At startup it builds the zip and serves it from a
built-in web server on TCP port 8101 (`resource-pack.host`). Each joining player is
offered the pack at the address they used to connect. `/items pack` re-sends a changed
pack to everyone online. Open the port to players in your firewall. Set
`resource-pack.host.public-address` when players join through a proxy, or turn
`resource-pack.host.enabled` off to host the zip elsewhere. To combine it with another
server pack, merge its `assets/` into that pack instead.

The custom-model namespace is set by `resource-pack.namespace` in `config.yml`.

Hats use the `slot: head` setting: worn without an armour layer, they are drawn by their item model,
like a carved pumpkin, scaled to sit over the skin's outer layer. The umbrella's `use-pose: trident`
raises the arm while right-click is held, and its item model shows it open only then. Don't use `spyglass`
for props: the client draws that pose's item on the head at half size, not in the hand.

## Fishing items

Items owns the IDs, names, models, durability and recipes of everything [UCUCraft Fishing](fishing/README.md) uses; Fishing decides where fish bite, rod stats and bait effects.

- 32 fish `fish_<kind>` on cod or salmon bases, so a furnace, smoker or campfire cooks them. Names are coloured by rarity.
- Rods `copper_rod`, `iron_rod`, `gilded_rod`, `deepsea_rod`, crafted like a vanilla rod from copper, iron, gold and iron, or diamond, iron and a prismarine shard. Fishing refuses a cast above the caster's country era.
- Bait `worms` (dug up by Fishing), `chum` (two sprats or minnows and bone meal) and `glow_lure` (glow ink sac, string, iron nugget).
- `message_bottle` and `sea_chart` for sunken coffers.

New item keys:

| Key | Meaning |
|---|---|
| `max-damage` | Durability of a tool on a damageable base, such as a rod. |
| `placeholder` | `{ shape: fish\|rod\|bait\|bottle\|chart, colors: [body, accent] }`. The pack writes a model for the item and, unless the jar bundles art at `textures/item/<model path>.png`, seeds that file with a drawn icon until you replace it. |
| `fuel-ticks` | Burn time in a furnace (1600 = 8 items, like coal). A custom item without it never burns. The base must be a vanilla fuel. |
| `vanilla-uses` | `true` lets furnaces, campfires and villagers treat the item as its base material. The fish use it so they cook as cod and salmon. |

Recipe `type` is `shaped`, `shapeless`, `furnace`, `smoker`, `blast_furnace` or `campfire`. The cooking types take `input`, `result`, `experience` and `cooking-time`.

Item and recipe definitions added in a newer version are merged into an existing config on startup. To turn a recipe off, set `enabled: false` rather than deleting it.

## Plugin API

Other plugins load these from Bukkit's services manager:

- `CustomItems`: build a stack by ID, read the ID of a stack, list IDs. Fishing builds every fish, rod and bait through it.
- `ItemsApi`: create a stack by ID and amount, read an ID, list IDs. Farming uses it.
- `ShimmerApi`, `EnderstoneOres` and `BlacksmithAccess` as described in their sections.
- `ShimmerDissolveEvent`: fired when shimmer takes an item apart. It carries the original stack, the mutable drop list, the remainder that floats back whole, the item's remaining durability and the thrower.

## Blacksmith hammer

Five iron ingots and two sticks make a reusable hammer. Only a blacksmith can craft it. Skills supplies the class check and anvil interaction. See the [forge guide](../ucucraft-skills/docs/blacksmith.md).

## Enderstone ores

The Endstone Blight event places five mineral variants. Items uses a native ore block for mining and a custom model for its appearance. Fortune uses the native drop table. Silk Touch yields the matching placeable sample.

The five IDs are `enderstone_diamond_ore`, `enderstone_gold_ore`, `enderstone_iron_ore`, `enderstone_redstone_ore` and `enderstone_coal_ore`. Distribute the generated resource pack to players to show the custom textures. They show as vanilla end stone with the matching vanilla ore's veins, so they follow the player's resource packs.
