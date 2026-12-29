"""Check the recipe book against the jars installed by the server smoke test."""

import io
import json
import sys
from pathlib import Path
from zipfile import ZipFile

mods = Path(sys.argv[1])
core, = mods.glob("mineheim-core-*.jar")
ships, = mods.glob("shippy-ships-*.jar")
with ZipFile(core) as outer:
    nested, = [name for name in outer.namelist()
               if name.startswith("META-INF/jars/mineheim-islands-") and name.endswith(".jar")]
    islands = io.BytesIO(outer.read(nested))
builders = ("ship_builder", "barge_builder", "cog_builder", "caravel_builder",
            "galleon_builder", "ship_builder_deco", "ship_builder2")

with ZipFile(islands) as book, ZipFile(ships) as recipes:
    ingredient = "#minecraft:logs"
    for name in builders:
        recipe = json.loads(recipes.read(f"data/shippy-ships/recipe/{name}.json"))
        inputs = recipe["key"].values() if "key" in recipe else recipe["ingredients"]
        if list(inputs) != [ingredient]:
            sys.exit(f"{name} no longer uses {ingredient} alone")

        unlock = json.loads(book.read(f"data/mineheim_islands/advancement/recipes/ships/{name}.json"))
        criterion, = unlock["criteria"].values()
        if (criterion["trigger"] != "minecraft:inventory_changed"
                or criterion["conditions"]["items"] != [{"items": ingredient}]
                or unlock["rewards"]["recipes"] != [f"shippy-ships:{name}"]):
            sys.exit(f"Obtaining {ingredient} must teach {name}")
        ingredient = recipe["result"]["id"]

    if ingredient != "shippy-ships:ship_builder":
        sys.exit("The decorative builder must convert back to a sailboat builder")
