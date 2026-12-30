# Changelog

All notable changes to this pack are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Hearth & Comfort 1.1.0 brings the Hearth fireplace and the Mug of Cocoa.
- Wooden portals: craft two from logs and an ender pearl, give them the same name, and step from one to the other. Metal still has to go by ship.
- A smith's forge, made from copper, logs and stone. It repairs anything that wears out for free, and upgrades weapons, tools, armour and shields to level 4 for more damage, armour and durability.
- Useful Carts: a hand cart you pull yourself, and supply carts and wagons for a horse. H hitches and lets go. A cart is left behind when its puller goes through a portal, so it cannot carry metal past one.
- Hostile mobs grow stronger with each tier of biomes, from the Meadows to the Plains. Some carry one or two stars: they are bigger, tougher, hit harder and drop more.
- Five bosses, one for each tier: Skovhorn, Rotvid, Mosekong, Isgrim and Solbrand. Each has an altar in its own land and rises when you lay the right offering on the stone.
- The carved rune, made from stone and flint, flies towards the altar of the next boss.
- Antler, Rooted, Bog Iron and Frost pickaxes, made from what the bosses drop.
- Boss trophies: hang one and use it to take that boss's power, then press B to call on it for five minutes.
- A smithing table can be made from copper ingots.
- A shield can be made from planks and leather, long before you find iron.
- Night raids: after you beat a boss, mobs of its land sometimes attack your home in three waves. Win and every defender gets spoils. The game rule `mineheim_wilds:raids` turns them off.
- Sea serpents hunt boats on deep water at night and in thunderstorms. They drop meat, which cooks into a strong meal, and scales, which make a longer-lasting shield.
- Storms at sea bring fog, spray and a wind that pushes boats along.

### Changed

- The Mineheim mods now ship as one mod, Mineheim Core. Existing worlds keep working.
- Copper, iron, gold, emerald, diamond, redstone and lapis ores now need the pickaxe made from the last tier's boss. Iron and diamond pickaxes no longer mine them.
- Stamina refills four times as fast and after a shorter pause. Swings, jumps and mining cost less of it, and sneaking costs nothing.
- A new world starts on a warm island with room for animals and the altar of the first boss, never in the snow or on an islet.
- You can always swim up, even with no stamina left.
- Shields parry: raise one just before a hit lands and the attacker is thrown back twice as far as by a block, at no cost in stamina. A plain block pushes attackers back too. Bosses and sea serpents hold their ground.

### Fixed

- Skills keep working after you die. Your levels came back, but the health, speed, strength and everything else they give could be gone.
- Each piece of fur now keeps out its own share of the cold around you, and a full set all of it. Freezing winds still get through. A fur coat alone used to be enough, and fur worked just as well soaked: wet fur now lets the cold in until you dry off.

## [1.3.0] - 2026-12-25

### Added

- The Skills screen says what a transfer will take and give before you press Transfer.
- The Skills screen says why Bottle XP cannot be used, and turns the button off until it can.

### Fixed

- The recipe book lists the mead fermenter once you have an iron ingot, and the mead bases once you have a honey bottle.
- An unfinished cog is drawn see-through while you are close to it, so you can see yourself and the builder on a pier.
- O sleeps aboard a ship again and R only opens the Skills screen: the Iris shader pack screen now defaults to J and reload shaders has no key. Saved controls are kept, so with an existing install, change them in Options > Controls > Key Binds.
- A first grave no longer logs a missing temperature source error.
- A skill transfer that would add nothing to the other skill, being too small or into a skill at its highest level, is refused instead of taking the points.
- Replacing a mead fermenter and starting a new batch now takes the full half day, even in the same spot.
- In the Modrinth pack, an unvented campfire keeps producing hazardous smoke after cooking finishes.
- Smoke trapped in a room no longer harms anyone on its roof, upstairs or beyond its walls and closed doors. An open door still lets it through.
- Picking up logs reveals the sailboat builder in the recipe book. Each builder reveals the next conversion.

## [1.2.0] - 2026-12-21

### Added

- A new world is an archipelago of islands separated by open sea, with spawn on a Meadows island and the later ore tiers on islands across the sea.
- Ores by biome tier through Regional Resources: coal in Meadows, copper in the Black Forest, iron in the Swamp, gold and emerald in the Mountains, and diamond, redstone and lapis in the Plains. Vanilla ore features for those ores are removed, ore veins are off, and each ore checks the surface biome above it.
- Mineheim Islands companion mod, and Regional Resources built from source into the pack.

## [1.1.0] - 2026-12-18

### Added

- Mineheim Mead: a mead fermenter, three mead bases and three meads (healing, swiftness, warding). Fill the
  fermenter with a base and give it a roof; half a day later it holds six meads, each good for five minutes.
- Iris and the Complementary Reimagined shader, switched off. Press K in a world to turn it on.

### Changed

- Sodium 0.9.2 in place of 0.9.4, the newest version that works with Iris.
- A new pack icon: a painted round shield over two crossed axes.

### Fixed

- Stamina shows as one short bar instead of rows of icons, so it no longer covers the portal message
  and other text above the hotbar.

## [1.0.0] - 2026-12-17

### Added

- The Mineheim pack for Minecraft 26.1.2 on Fabric: food effects in place of hunger, stamina and
  parrying, comfort and Rested, indoor smoke, sailing ships, skills, cold, graves and a world map.
- No Ore Through Portals: metal and ore cannot be carried through a portal.
- Skills lose 5% of their progress on death, and the lost progress cannot be picked back up.
