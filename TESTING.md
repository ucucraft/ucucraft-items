# Testing and known bugs

This file feeds the repo's GitHub issues. Each `###` entry under **Known bugs** becomes a Bug issue, and each one under **To test** a Testing issue. After adding entries, run `python3 scripts/sync_issues.py <path to this checkout>` from [ucucraft/.github](https://github.com/ucucraft/.github). It opens the missing issues and writes their numbers after the headings. When an issue is closed, remove its entry.

## Known bugs

No known bugs.

## To test

### Rose gold, the lockpick and the armour revamp · #2

**Kind:** Needs testing · **Environment:** scratch Paper 26.4 server, real client with the Items pack

- [ ] Raw Rose Gold Alloy (shapeless), smelting, and the full rose gold armour set with its textures
- [ ] Armour values per tier as in the README, applied the moment vanilla armour is worn
- [ ] Full-set bonuses: leather Speed, gold Haste and Speed; diamond and netherite unchanged
- [ ] Chainmail recipe from iron ingots and nuggets
- [ ] Vanilla recipes refuse every custom item

### Season, weather and farm items · #3

**Kind:** Needs testing · **Environment:** as above, with Mobs, Weather and Farming

- [ ] Worn items draw on the head or as armour layers (hats, Fur Coat, Linen Shirt, Snowshoes, Hobnail Boots, Ice Skates)
- [ ] Held items and finds have names, lore and models in English and Ukrainian
- [ ] Seeds, harvests and dishes: food values, bowls and bottles coming back, Coffee's Speed and Haste
- [ ] All crop stage models in the bundled pack

### Blacksmith hammer and Enderstone ores · #4

**Kind:** Needs testing · **Environment:** with Skills, Countries and Weather (world events)

- [ ] Only a blacksmith can craft the hammer
- [ ] Enderstone ores placed by the Blight show their custom texture; Fortune uses the native drops; Silk Touch gives the placeable sample
- [ ] `/items pack` rebuilds the pack after a texture edit

### Fish sprites · #6

**Kind:** Needs testing · **Environment:** real client with the Items pack, on a server that had run an older version (seeded fish placeholders in `plugins/UcucraftItems/textures/item/fish/`)

- [ ] All 32 fish show their drawn sprite in the inventory, in hand, in item frames and on the ground
- [ ] The old seeded fish placeholders are moved to `textures/old-placeholders/` on startup, and a fish PNG edited by hand stays and wins
- [ ] Rods, bait, the message bottle and the sea chart use their bundled sprites after placeholder migration
- [ ] Drops, seeds, produce, dishes and weather materials show 16×16 sprites in the inventory and in hand
- [ ] Hats and props switch from inventory icons to equipped models. Check both umbrella states, clothing layers and all four crop stages

### Shimmer · #5

**Kind:** Needs testing · **Environment:** live server, survival

- [ ] A Shimmer Bucket pours one shimmer block that stays put and leaves an empty bucket
- [ ] Walking or falling in gives Levitation and lifts the player out
- [ ] An item thrown in comes apart into its ingredients, fewer the more worn it is
- [ ] One iron ingot gives 9 nuggets, never an iron block; 9 ingots never give more than they cost
- [ ] One iron or gold nugget, a diamond, blue dye and blue wool float back whole; a rose gold helmet gives rose gold ingots, never gold
- [ ] Ingredients shimmer drops float and don't come apart again
- [ ] Items sharing a base material come apart by their own recipe only: plain paper, a paper template and a class scroll never give rice and a bowl; a rice bowl still gives rice and a bowl
- [ ] An enchanted trident floats back washed of its enchantments; a curse stays; an enchanted book becomes a book
- [ ] An empty bucket scoops the shimmer back into a Shimmer Bucket
- [ ] Shimmer blocks are still there after a restart
- [ ] A pool shows the animated shimmer sheet on its top and open sides, at the water's height, with no flicker and no seams between blocks; a single block and a 2×2×2 pool both look right
- [ ] Placing or breaking a block beside a pool closes or opens that face; scooping shimmer removes its sheet
- [ ] After a restart and after flying away and back, each pool has its sheet exactly once

### Hang glider

**Kind:** Needs testing · **Environment:** real client with the Items pack, survival

- [ ] Crafts from three sticks, four leather and a phantom membrane; English and Ukrainian name and lore
- [ ] Icon and worn wings show the elytra in canvas colour; the broken icon when nearly worn out
- [ ] Jumping from a height opens it and glides like an elytra, losing durability as it flies
- [ ] A firework rocket used while gliding does nothing, stays in hand (count unchanged after relog) and shows the action bar note
- [ ] A vanilla elytra still takes firework boosts
- [ ] Repairs with phantom membrane in an anvil and keeps its name and model
