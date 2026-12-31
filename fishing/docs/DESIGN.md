# Fishing design notes

Fishing used to be vanilla: one rod, one loot table, the same cod everywhere. Cooked cod was already on the era ladder (Settlement 12, Iron 64, Golden 160) and the trade proposal names fishing ports as a provisions export, but nothing made one place's fishing different from another's. This plugin gives fishing the same shape as the rest of the Sundered Sea: what you catch depends on where you are, the country era decides your tools, the best catches are far away, and the haul feeds other systems.

## How it ties into progression now

| System | Hook in 0.9.0 | What it asks of players |
|---|---|---|
| Countries eras | Rods are gated by country era at the cast, like BlockShips kits at the helm. Strength-6 legends need the Diamond-Age rod. | A traded rod still follows the ladder. Legendary fish are a late-game goal. |
| Regions (Natural Resources) | 7 kinds bite only in named regions (Aurum golden carp, Wreckers grouper, Coralmere queen); many more are boosted there. Treasure supplies follow the region. | Visit, settle or trade for a region's fish. |
| Climate belts and seasons (Weather) | Kinds are bound to belts; herring peaks in winter, sturgeon in spring, salmon in autumn. Stocks regrow fastest in spring. | Plan around the calendar. |
| Weather and sky events | Storm marlin only in storms at sea; aurora char, eclipse eel, blood piranha only during their event; ember carp surge during eruptions. | Events become a reason to drop everything and fish. |
| Sea travel | Open-sea kinds (tuna, swordfish, abyss angler) need water more than 16 blocks from land; deep kinds need depth. Coffers lie 250–900 blocks out. | Boats and ships are part of fishing. |
| Fish stocks | Every 64-block cell drains with each catch and regrows over hours. | Home water runs thin; outposts, voyages and trade beat grinding one pond. |
| Enchanter (Skills) | Treasure gives the water enchantments as books at level I, and rarely Frost Walker or Mending, which no table gives. | Runesmiths need fishers. Enchanted rods feed back into fishing luck. |
| Professions | Profession scrolls are rare treasure, weighted by region. | A second, non-combat route to a class. |
| Regional scarcity | Treasure supplies mirror the Mobs regional finds: lapis where it is missing, raw copper in Glacier. | Fishing is an alternative supply line for scarce goods. |
| Era payments | Cooking a sized fish gives several vanilla cooked cod or salmon, so the existing cod requirements keep working. | A big catch is worth more toward the ladder than a small one. |
| Mobs sea life | Whales and Isleback turtles grant Luck, which raises treasure and rare fish. | Fishing from a ship among whales is the best luck available. |

## Next steps you asked to hold

These are designed to fit what exists; none is built yet.

**Era payments.** Add a Countries requirement type `fish` that reads a small `FishingApi` service (`kindOf`, `rarityOf`, `weightOf`, `placeOf` on an item stack). Then a milestone can ask for "3 rare fish", "a 50 kg+ catch" or "fish from two regions" next to the cooked-cod option. The `place` tag on every sized fish is set at the catch, so it can also certify origin for the provisions parcels in the trade-era proposal: a Shiverfjord herring crate proves where it was packed without a station serial.

**Food plugin.** Fish dishes that offset Weather cold and heat debuffs would make fishers the suppliers of northern and desert expansion. Freshness (raw fish spoils, smoked and salted keeps) would use the smoker the Settlement era unlocks and make transport matter.

**Angler profession (on hold).** If fishing earns a class, candidate levels that reuse what is here: L1 read the water (exact stock, kinds that can bite now, shoal particles as a visual cue); L2 a wider hook zone and a chance to keep bait; L3 crab pots and fish traps that fill slowly in claimed water from the local stock; L4 a sense for legendary kinds and a second size roll. A useful test before deciding: whether players already treat fishing as their main route once eras ask for fish.

## Further ideas

- **Trawl nets on ships.** A net on an Iron-era BlockShips cargo ship catches common and deep kinds passively while sailing open water and drains sea stocks fast. Pirates prefer a laden trawler; a hooked legend can draw a Wreckmaw Shark from the Mobs sea encounters.
- **Fish ponds.** A claimed, enclosed pond breeds common kinds slowly, giving a steady cod supply. Regional kinds only breed in their home belt, like the Natural Resources kindred rule for plants.
- **Fishing rights.** Claimed water could drain twice as fast for foreigners, or need a trust or alliance, turning rich fishing grounds into a diplomatic matter.
- **Titles and placeholders.** Journal completion titles and a records leaderboard for TAB.

## Open questions

1. **Treasure supplies outside the Mobs table.** Regions Mobs does not cover (Lanternport, Rustreach, Coralmere and others) got a first guess at their scarce good. Check them against `OreProvinces`.
2. **Reel key on land.** Holding jump makes a player hop on land. Sneak is the alternative but dismounts boats. Keep jump, or let each player choose?
3. **Stock cell size.** 64 blocks means a settlement's shoreline spans a few cells. Larger cells make depletion bite harder.
4. **Coffer contention.** Anyone who reaches a placed coffer can loot it, which fits piracy. Lock it to the chart holder for a few minutes?

## Decided

- **No vanilla treasure (2026-12-18).** The vanilla fishing loot table is fully replaced; enchanted books and enchanted bows no longer come from fishing. Enchanting is being reworked separately, so fishing feeds it through rune templates only.

## Tuning

The tension-bar defaults were set by simulating 300 fights per behaviour and difficulty with a player who reacts 0.2 s late. On a plain rod, easy kinds (difficulty 2–4) land almost always, difficulty 6 lands 80–100%, and difficulty 10 lands 8–94% depending on behaviour (thrashers and darters are hardest). The Iron rod roughly doubles the hardest rates, and the Deep-Sea rod reaches 50–100%. Real players learn the bar, so treat these as lower bounds.
