# AGENTS.md

Mineheim is a Valheim-style survival modpack for Minecraft 26.1.2 on Fabric, built with
[packwiz](https://packwiz.infra.link/). `pack/` is the pack, `core/` is Mineheim Core (the wrapper mod
that nests the eight Mineheim mods), `mod/` is No Ore Through Portals, `mead/` is Mineheim Mead,
`islands/` is Mineheim Islands, `fixes/` is Mineheim Fixes, `portals/` is Mineheim Portals, `smithy/`
is Mineheim Smithy and `wilds/` is Mineheim Wilds (Fabric mods made for it), and `capture/` is a client
gametest that takes the gallery screenshots and films the trailer.

## Commands

Java 25, Python 3 with Pillow, and packwiz on `PATH` (`go install github.com/packwiz/packwiz@<commit in ci.yml>`).

```sh
(cd mod && ./gradlew spotlessApply)                     # format the mod
(cd mod && ./gradlew spotlessCheck runGametest)         # the mod's gate: format, compile, gametests
(cd mead && ./gradlew spotlessCheck runGametest)        # Mineheim Mead's gate: format, compile, gametests
(cd portals && ./gradlew spotlessCheck runGametest)     # Mineheim Portals' gate: build the mod/ jar first for the metal test
(cd smithy && ./gradlew spotlessCheck runGametest)      # Mineheim Smithy's gate: format, compile, gametests
(cd wilds && ./gradlew spotlessCheck runGametest)       # Mineheim Wilds' gate: format, compile, gametests
scripts/regional-source.sh                              # build pinned Regional Resources for Islands tests
(cd islands && ./gradlew spotlessCheck runGametest)     # Mineheim Islands' gate: format, compile, gametests
(cd fixes && ./gradlew spotlessCheck runGametest)       # Mineheim Fixes' gate: format, compile, gametests
python3 scripts/mead_art.py                             # redraw Mineheim Mead's textures
python3 scripts/portal_art.py                           # redraw Mineheim Portals' models and textures
python3 scripts/smithy_art.py                           # redraw Mineheim Smithy's model and textures
python3 scripts/boss_art.py                             # redraw Mineheim Wilds' boss textures and spoils
python3 scripts/journey_art.py                          # redraw Mineheim Wilds' altar, trophy, rune and pickaxe art
python3 scripts/raid_art.py                             # redraw Mineheim Wilds' raven banner and shield
python3 scripts/sea_art.py                              # redraw Mineheim Wilds' serpent, its drops and the scale shield
(cd pack && packwiz refresh)                            # after editing anything in pack/
python3 -I scripts/bundle.py VERSION OUT JAR...         # nest the Mineheim mods into one deterministic jar
scripts/build.sh                                        # build the companion mods into Mineheim Core, export build/dist/*.mrpack and *-curseforge.zip
scripts/server-smoke.sh build/dist/Mineheim-1.0.0.mrpack   # boot a dedicated server from the export, then stop it
scripts/capture.sh                                      # real captures on Xvfb, muted, into docs/screenshots/ and media/header.png
CAPTURE_ONLY=mead,grave scripts/capture.sh              # only these scenes while iterating (names as in Captures.java)
CAPTURE_PLAYTEST=all scripts/capture.sh                  # a bot fights each boss (or those named) in the pack and reports health and stamina
CAPTURE_PLAYTEST=systems scripts/capture.sh              # it tries powers, runes, portals, the forge, the cart, swimming, a parry, a raid, the cold and dying (systems:raid,swim for some)
CAPTURE_PLAYTEST=start scripts/capture.sh                # checks fresh worlds (PLAYTEST_ROUNDS seeds 1..N, or start:SEED,SEED) for spawn, opening resources, Meadows altar and first night
python3 scripts/server-playtest.py 120                          # after server-smoke.sh: four players raid, fight Skovhorn and roam a dedicated server for 120 minutes
gh workflow run playtest.yml --ref <branch> -f what=all    # any of these on CI (what=server -f rounds=120), with the logs and screenshots in the artifact
scripts/film.sh shoot hall                              # render one film shot (names in Film.java) to build/film/hall.mp4
scripts/film.sh cut                                     # cut the shots in build/film/ into build/film/mineheim.mp4
python3 scripts/icon.py                                 # redraw media/icon-400.png
```

## Conventions

- Add a mod with `packwiz modrinth add <slug>`, pin it (`packwiz pin`), and pick a file that is also on
  CurseForge so the CurseForge export links to it; set the metafile's `[update.curseforge]` IDs from an
  exact fingerprint match. Credit the mod with its licence in the README table.
- One system per job: Food Overhaul is the food system (vanilla hunger is off through Health
  Regeneration Overhaul), Experience Skills the skills system. Do not add a second mod that draws a
  food, stamina or skills HUD.
- Config files that differ from a mod's defaults live in `pack/config/`; keep everything else at
  defaults so mod updates carry their own fixes.
- Regional Resources, No Ore Through Portals, Mineheim Islands, Mineheim Mead, Mineheim Fixes,
  Mineheim Portals, Mineheim Smithy and Mineheim Wilds are not released separately on the stores, so
  `scripts/build.sh` builds them from source and `scripts/bundle.py` nests them into one
  `mineheim_core` jar, Mineheim Core, which is the only one of them added to the staged pack and is
  published on its own CurseForge project. Hearth & Comfort is a normal pinned CurseForge metafile.
  `regional_ref` in `scripts/regional-source.sh` pins its commit.
- CurseForge accepts a jar from outside CurseForge only when it is on its approved non-CurseForge list.
  Smoky Firewood is not, so the CurseForge zip leaves it out and `docs/store.md` omits its smoke line.
- Captures save the last frame the game drew, because Sodium and Iris fail when the client gametest
  renders its own screenshot, and end with `Runtime.halt`, because Xaero's World Map deadlocks the
  gametest disconnect.
- Keep Sodium on a version the pinned Iris accepts: Sodium 0.9.4 refuses to start with Iris 1.11.4.
- Iris stays at defaults except `pack/config/iris.properties`, which picks the bundled shader and
  leaves it off.
- `media/header.png` is the header frame the capture takes with the title set over it by
  `scripts/header.py` (Metamorphous, OFL, in `scripts/fonts/`). It heads the README and the store description.
- The film renders one frame per game tick, with the partial tick held at 1 and Iris's clock moved one
  frame per tick (`IrisTimerMixin`), so it plays smoothly however slowly the machine draws it. Shots
  render on CI with the Film workflow, one runner each, which uploads the cut as the `film` artifact.
- Every player-facing change adds a bullet under `## [Unreleased]` in CHANGELOG.md.

## Release

Set `version` in `pack/pack.toml` and the `gradle.properties` of `mod/`, `mead/`, `islands/`, `fixes/`, `portals/`, `smithy/` and `wilds/`, move the Unreleased notes under a dated
heading, merge, then push a signed `v<version>` tag. `.github/workflows/release.yml` builds the
packs and attaches the `.mrpack` (and the CurseForge zip when CurseForge is set up) to the GitHub
release. CurseForge publishing needs variable `CURSEFORGE_PROJECT_ID` for the pack and variable
`CURSEFORGE_CORE_PROJECT_ID` for Mineheim Core, secret `CF_API_KEY` for uploads and secret
`CURSEFORGE_CORE_API_KEY` for reads. With both project variables set it uploads Mineheim Core first,
waits for its approval, exports the CurseForge pack against that file id and uploads the pack; with
neither set it only publishes the GitHub release. `scripts/curseforge.py` holds this logic and
`scripts/export-curseforge.sh` exports the CurseForge pack without rebuilding the mods;
`CORE_PROJECT_ID` and `CORE_FILE_ID` make it list Mineheim Core as a manifest entry.

The store copy is `docs/store.json`, with the description in `docs/store.md` for CurseForge and the
Mineheim Core page in `docs/core.md`. `store-drift.yml` compares the pack's copy with its
live page and reports any difference in the `store-drift` issue. Nothing checks the Mineheim Core page.

## Standards

- `repo-standards`: the RS-* requirements every cjber repo meets; its `audit.py` checks this repo.
- `game-mod` and `minecraft-mod`: store, capture and icon rules for cjber's mods and packs.
