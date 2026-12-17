# Mineheim

A Valheim-style survival modpack for Minecraft 26.1.2 on Fabric: timed food buffs instead of hunger,
stamina, comfort and Rested, sailing, skills, and no metal through portals.

[![CI](https://github.com/cjber/mineheim/actions/workflows/ci.yml/badge.svg)](https://github.com/cjber/mineheim/actions/workflows/ci.yml)
[![Modrinth](https://img.shields.io/modrinth/dt/mineheim?logo=modrinth&label=Modrinth)](https://modrinth.com/modpack/mineheim)

![A spruce longhouse with smoke rising from the roof](docs/screenshots/mineheim-1-longhouse.png)

## What the pack plays like

- **Food, not hunger.** There is no hunger bar. Each food you eat gives a timed effect, and you can
  have three at once. Health regenerates on its own.
- **Stamina and blocking.** Sprinting and jumping drain a stamina bar, and a well-timed shield
  block parries the attack.
- **Comfort and Rested.** Furnish your home to raise its comfort. Stay by the fire under a roof, or
  sleep, to become Rested: regeneration and a little speed, for longer the more comfortable the
  home is.
- **Smoke.** Fires indoors fill the room with smoke unless you leave it a way out, so a longhouse
  needs a smoke hole or a chimney.
- **Metal stays in its world.** Iron, gold and copper ores, raw metal, ingots, nuggets and metal
  blocks cannot go through a portal. Leave them in a chest before you step through.
- **Sailing.** Build ships and sail the coast to reach new land.
- **Skills.** Walking, mining, fighting, swimming, fishing and more level up as you use them, each
  giving small bonuses. Dying costs 5% of every skill's progress.
- **Cold.** Cold biomes and winter nights freeze you; fires and warm clothing keep you going.
- **Graves.** When you die your items stay in a grave where you fell.
- **Exploration.** Press M for a world map that fills in as you travel.
- **A shader, if you want it.** Complementary Reimagined is included and switched off. Press K to turn
  it on or off.

Resting by the hearth, with the Rested buff and three food effects in the corner:

![Resting by the hearth with three food effects](docs/screenshots/mineheim-2-hearth.png)

A fight on the path home, with the stamina bar part spent:

![Fighting with the stamina bar part spent](docs/screenshots/mineheim-4-stamina.png)

Carrying iron into a portal stops you at the edge:

![Metal cannot pass through portals](docs/screenshots/mineheim-5-portal.png)

A cog under sail off the coast:

![A cog under sail off the coast](docs/screenshots/mineheim-6-ship.png)

The skills screen, opened with R:

![The skills screen](docs/screenshots/mineheim-7-skills.png)

Freezing in the snow, beside a campfire that has gone out:

![Freezing in the snow](docs/screenshots/mineheim-8-cold.png)

The grave left where you died:

![A grave holding what you dropped when you died](docs/screenshots/mineheim-9-grave.png)

The world map fills in as you travel:

![The world map](docs/screenshots/mineheim-10-map.png)

## Install

Mineheim is on [Modrinth](https://modrinth.com/modpack/mineheim). You need Minecraft Java Edition and a launcher that installs Modrinth or CurseForge modpacks, such as
Prism Launcher, the Modrinth App or the CurseForge app.

1. Download `Mineheim-<version>.mrpack` (Modrinth format) or `Mineheim-<version>-curseforge.zip`
   (CurseForge format) from the releases.
2. Import it in your launcher. The launcher downloads every mod and sets up Minecraft 26.1.2 with
   Fabric.
3. Give the game at least 4 GB of memory.

## Run a server

1. Install Java 25.
2. Install the server side of the pack into an empty folder. With Python 3:

   ```sh
   python3 scripts/install.py Mineheim-<version>.mrpack server --side server
   ```

   This downloads only the mods a server needs and checks each file's hash.
3. Download the Fabric server launcher for Minecraft 26.1.2 and loader 0.20.1 from
   <https://fabricmc.net/use/server/> into the same folder, and start it:

   ```sh
   java -Xmx4G -jar fabric-server-launch.jar nogui
   ```

Every player needs the same pack version as the server.

## Mods

| Mod | Author | Licence | What it does here |
| --- | --- | --- | --- |
| [Hearth & Comfort](https://github.com/cjber/hearth-and-comfort) | cjber | MIT | Comfort around your bed and the Rested buff, as in Valheim |
| [No Ore Through Portals](mod/) | cjber | MIT | Stops you carrying metal through a portal, so ore travels by ship or on foot |
| [Food Overhaul](https://modrinth.com/mod/food-overhaul) | TheRedBrain | MIT | Foods give timed effects instead of filling a hunger bar; up to three at once |
| [Food Overhaul - Vanilla Foods](https://modrinth.com/mod/food-overhaul-vanilla-foods) | TheRedBrain | MIT | Food Overhaul effects for vanilla foods |
| [Food Overhaul - Farmer's Delight](https://modrinth.com/mod/food-overhaul-farmers-delight) | TheRedBrain | MIT | Food Overhaul effects for Farmer's Delight meals |
| [Farmer's Delight Refabricated](https://modrinth.com/mod/farmers-delight-refabricated) | vectorwing and MehVahdJukaar | MIT | Crops, a cooking pot and cooked meals |
| [Health Regeneration Overhaul](https://modrinth.com/mod/health-regeneration-overhaul) | TheRedBrain | MIT | Health regenerates on its own and the vanilla hunger system is turned off |
| [Stamina Attributes](https://modrinth.com/mod/stamina-attributes) | TheRedBrain | MIT | A stamina bar that sprinting, jumping and fighting drain |
| [Blocking Overhaul](https://modrinth.com/mod/blocking-overhaul) | TheRedBrain | MIT | Shield blocking and parrying that cost stamina |
| [Resource Bar API](https://modrinth.com/mod/resource-bar-api) | TheRedBrain | MIT | Draws the health and stamina bars |
| [Experience Skills](https://modrinth.com/mod/experience-skills) | CoolerProMC | MIT | Skills that level up as you use them, with a small loss on death |
| [Shippy Ships](https://modrinth.com/mod/shippy-ships) | Caesius_Leo | Custom (modpacks allowed with credit) | Sailing ships you build and steer |
| [Ingenium API](https://modrinth.com/mod/ingeniumapi) | Caesius_Leo | MIT | Library for Shippy Ships |
| [Treeliable](https://modrinth.com/mod/treeliable) | evanbones | MIT | Trees fall when you chop the trunk |
| [Smoky Firewood](https://modrinth.com/mod/smoky-firewood) | GeoRgiO | MIT | Campfires and furnaces give off smoke that needs a chimney or smoke hole to escape |
| [Frostiful](https://modrinth.com/mod/frostiful) | TheDeathlyCow | LGPL-3.0 | Cold biomes and winter nights freeze you; fires and warm clothing keep you going |
| [Thermoo](https://modrinth.com/mod/thermoo) | TheDeathlyCow | LGPL-3.0 | Temperature library for Frostiful |
| [The Graveyard](https://modrinth.com/mod/the-graveyard-fabric) | finallion | GPL-3.0 | Graveyards and crypts with undead and bosses |
| [VillagersTradingPlus](https://modrinth.com/mod/villagerstradingplus) | finallion | GPL-3.0 | Required by The Graveyard |
| [Universal Graves](https://modrinth.com/mod/universal-graves) | Patbox | LGPL-3.0 | Your items stay in a grave where you died |
| [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) | thexaero | All rights reserved (modpacks allowed) | A full-screen map that fills in as you explore |
| [Fabric API](https://modrinth.com/mod/fabric-api) | FabricMC | Apache-2.0 | Library |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | FabricMC | Apache-2.0 | Library |
| [Cardinal Components API](https://modrinth.com/mod/cardinal-components-api) | Ladysnake | MIT | Library |
| [GeckoLib](https://modrinth.com/mod/geckolib) | GeckoLib team | MIT | Animation library |
| [Polymer](https://modrinth.com/mod/polymer) | Patbox | LGPL-3.0 | Library |
| [Text Placeholder API](https://modrinth.com/mod/placeholder-api) | Patbox | LGPL-3.0 | Library |
| [YetAnotherConfigLib](https://modrinth.com/mod/yacl) | isXander | LGPL-3.0 | Config library |
| [Fzzy Config](https://modrinth.com/mod/fzzy-config) | fzzyhmstrs | TDL-M | Config library |
| [Mod Menu](https://modrinth.com/mod/modmenu) | TerraformersMC | MIT | Lists the mods and opens their settings (client) |
| [Sodium](https://modrinth.com/mod/sodium) | CaffeineMC | Polyform Shield 1.0.0 | Faster rendering (client) |
| [Iris Shaders](https://modrinth.com/mod/iris) | coderbot and IMS | LGPL-3.0 | Runs the shader below (client) |
| [Complementary Shaders - Reimagined](https://modrinth.com/shader/complementary-reimagined) | EminGT | [Complementary License 1.8](https://github.com/ComplementaryDevelopment/ComplementaryReimagined/blob/main/License.txt) (modpacks allowed with credit) | Softer light, haze and water; off until you press K (client) |
| [Lithium](https://modrinth.com/mod/lithium) | CaffeineMC | LGPL-3.0 | Faster game logic |
| [FerriteCore](https://modrinth.com/mod/ferrite-core) | malte0811 | MIT | Lower memory use |

Every licence above allows the mod to be included in a modpack. The pack links to each mod's
official download, except the two mods made for Mineheim, which ship inside the pack until they are
published on their own.

## Building the pack

`scripts/build.sh` needs Java 25, Python 3, git and [packwiz](https://packwiz.infra.link/). It
builds the two Mineheim mods, then writes `build/dist/Mineheim-<version>.mrpack` and
`build/dist/Mineheim-<version>-curseforge.zip`. `scripts/server-smoke.sh` starts a dedicated
server from the `.mrpack` and checks that it loads, and `scripts/capture.sh` takes the screenshots
above in a real game on a virtual display.

## Licence

The pack's own files and No Ore Through Portals are under the MIT licence. Each mod keeps its own
licence, listed above.
