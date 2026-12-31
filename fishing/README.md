# UCUCraft Fishing

Paper plugin (Paper 26.4 build 61, Java 25) that replaces vanilla fishing on the Sundered Sea. Fish belong to places: each of the 36 kinds bites in its own water, region, climate belt, season, time of day, weather or sky event. Big fish are fought on a visual tension bar, rods follow the country era ladder, bait steers what bites, every map cell has a fish stock that runs out, and treasure brings armor trims, enchanted books, profession scrolls, regional goods and message bottles that lead to sunken coffers. The [design notes](docs/DESIGN.md) explain how fishing feeds progression and what is planned next.

Requires **UcucraftItems**, which owns every fish, rod and bait ID, name, model and recipe. Optional: **Countries** (rod era gates, unclaimed coffer spots), **UcucraftNaturalResources** (regions and belts; region-bound kinds never bite without it), **UcucraftWeather** (seasons, local rain and conditions, sky events).

## Catching

1. **Cast.** The rod's era is checked against your country. Bite wait comes from the rod, the bait, the local stock and rain at the bobber.
2. **Bite.** The bobber dips and the action bar shows `! Bite !`. Reel in as usual.
3. **What bit.** A roll picks treasure (more with luck), junk (less with luck) or a fish from the catch table for this water.
4. **Line check.** Each fish has a strength 1–6 and each rod a line. One point over the line is a harder fight; more than `minigame.snap-margin` over snaps the line at once and the message says how strong a line the fish needs.
5. **Fight.** Kinds that fight show the tension bar: hold **jump** (space, works in boats) to push the green zone toward the reel end, let go to let it fall. Keep the fish marker ◆ inside to fill the meter on the left. Full lands the fish, empty loses it and the bait. Reeling in early gives up. Fish move by kind: steady, darter, sinker, floater or thrasher, faster with difficulty. Turn the bar off for everyone with `minigame.enabled: false`, or per kind with `minigame: false` in fish.yml.
6. **Landed.** Sized fish roll a weight (most land light; ★★★★ trophies are rare), carry the catcher and place in their lore, and enter your journal and the server records.

**Luck** is Luck of the Sea on the rod, the Luck attribute (whales and Isleback turtles near a ship grant it), rod luck and bait luck. It lifts treasure chance and every rarity tier above common.

## Rods and bait

| Rod (Items ID) | Era | Line | Zone | Notes |
|---|---|---:|---:|---|
| Fishing Rod (vanilla) | — | 2 | 0.24 | |
| `copper_rod` | Copper | 3 | 0.26 | 92% wait |
| `iron_rod` | Iron | 4 | 0.28 | 85% wait |
| `gilded_rod` | Golden | 4 | 0.30 | +2 luck: treasure rod |
| `deepsea_rod` | Diamond | 6 | 0.32 | Bigger sizes; the only rod for strength-6 legends |

Bait goes in the other hand and one is used per fish that bites: **worms** (dug from soil with a shovel, more in rain), **chum** (two sprats or minnows and bone meal; fast bites, drains the stock), **glow lure** (deep water), **sprat**, **minnow**, **herring** and **lanternfish** as live bait for predators and deep kinds, or **rotten flesh**. Effects live in `gear.yml`.

## Stocks

Each 64-block cell holds a number of catches by water type (open sea 80, lake 20). Every fish takes from it and it regrows over real hours, faster in spring and slower in winter. A thin stock bites slowly and hides rarer fish; the action bar warns at 35% and calls it fished out below 10%. `/fish here` shows the stock.

## Treasure and coffers

Treasure (`treasure.yml`) is a regional scarce good, an armor trim or enchanted book, a message in a bottle, a profession scroll or a sea curio. The books are the water enchantments at level I, and rarely Frost Walker or Mending, which no enchanting table gives. [Every enchantment's sources](../../ucucraft-skills/docs/enchantment-sources.md)

Right-click a **message in a bottle** to turn it into a **sea chart** marking a coffer 250–900 blocks away in unclaimed open water. Hold the chart for a compass on the action bar. Within 10 blocks the coffer appears on the sea floor with 3–5 treasure rolls. An emptied coffer disappears. Charts and coffers expire after a week.

## Field journal and records

`/fish` opens the journal: every kind in fish.yml order, caught kinds with your count, your best and the server record, unknown kinds with hints about where and when to look. Discovering 5, 10, 15 … kinds pays treasure rolls (`journal.milestones`). A new heaviest catch of a rare or better kind is announced in chat.

## Cooking

Cod and salmon bases cook in a furnace, smoker or campfire into vanilla cooked cod or salmon: one portion per `kg-per-portion` of weight, so a 60 kg sturgeon gives eight cooked salmon. The output still counts for era payments that ask for cooked cod.

## Commands

| Command | What it does |
|---|---|
| `/fish` or `/fish journal` | Open the field journal. |
| `/fish help` | List the commands. |
| `/fish here` | Read the water you look at: type, depth, place, belt, season, time, stock, rod line, luck, bait, and how many kinds can bite. |
| `/fish records` | The heaviest catch of every kind. |
| `/fish give <kind> [player] [kg]` | Admin: a fish of any kind and weight. |
| `/fish stock [set <percent>]` | Admin: read or set the stock of the cell you stand in. |
| `/fish test <kind>` | Admin: a tension-bar fight with any kind, using the rod in hand. |
| `/fish reload` | Admin: reload config.yml, fish.yml, gear.yml, treasure.yml and the language file. |

## Permissions

| Permission | Default | Grants |
|---|---|---|
| `ucucraft.fishing.use` | true | `/fish`, `help`, `journal`, `here`, `records`. |
| `ucucraft.fishing.admin` | op | Every admin node below. |
| `ucucraft.fishing.admin.give` | op | `/fish give`. |
| `ucucraft.fishing.admin.stock` | op | `/fish stock`. |
| `ucucraft.fishing.admin.test` | op | `/fish test`. |
| `ucucraft.fishing.admin.reload` | op | `/fish reload`. |

## Messages

Chat lines use the `[Fishing]` prefix in sea green `#3fb8a0`. The action bar carries short-lived state: the bite cue, the tension bar while a fight runs, catch results, stock warnings and the sea-chart compass. Each send marks the bar under the [sharing rule](https://github.com/n1n1n1q/ucucraft-map/blob/main/CONVENTIONS.md#sharing-the-action-bar), so the Weather season line yields. The tension bar is a gameplay display and refreshes continuously. New records of `records.announce-min-rarity` and up are server-wide chat announcements. Item lore and journal text come from the language file. Otherwise the plugin follows the [plugin conventions](https://github.com/n1n1n1q/ucucraft-map/blob/main/CONVENTIONS.md).

## Configuration

- `config.yml`: tension bar, catch chances, stocks, journal milestones, records, worms, bottles.
- `fish.yml`: every kind, with where and when it bites. The header documents each key.
- `gear.yml`: rod stats by Items ID and bait effects.
- `treasure.yml`: treasure categories, trims and books, scrolls by region, regional supplies, sea curios.
- `lang/en.yml`, `lang/uk.yml`: every player-facing string. New keys are added to an existing file on load.

A new fish needs an entry in UcucraftItems `items:` (ID, base material, name, model and a `placeholder` icon), then an entry in fish.yml naming that `item`. Run `/items pack` for the icon and `/fish reload`. The placeholder stands in until the fish has a sprite in `art/fish.py` in ucucraft-mobs, exported into the Items jar. `ConfigFilesTest` checks that every ID exists in the Items config above this folder, and every region key in a ucucraft-map checkout next to ucucraft-items.

Data files: `stocks.yml` (only cells below full), `records.yml`, `coffers.yml`, `journal/<uuid>.yml`.

## Building

```sh
sh gradlew build
```

Run it here, in `fishing/` of the ucucraft-items repository. The jar is `build/libs/ucucraft-fishing-0.9.0.jar`, a plugin of its own next to UcucraftItems. The build compiles against the Items build around it, and against Countries, Natural Resources and Weather checkouts next to ucucraft-items, or the matching jars under `libs/`.
