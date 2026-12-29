"""Plays the pack on a dedicated server with several players, then lets them roam for a long while.

Four players that Carpet stands in for fight a raid and the first boss together, then fly out over new
land while the memory and the tick time are read. Carpet is only here, never in the pack. Fails when the
server stops, a fight does not end as it should, the live memory keeps growing or the ticks fall behind.

Run scripts/server-smoke.sh first: it installs the server into build/server.

Usage: python3 scripts/server-playtest.py [MINUTES]
"""

import hashlib
import json
import math
import re
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SERVER = ROOT / "build" / "server"
CARPET = "https://cdn.modrinth.com/data/TQTTVgYE/versions/ygtmLbO3/fabric-carpet-26.1%2Bv260402.jar"
CARPET_SHA512 = (
    "d98b02eb2bd2c7594aac3913c7ddfc8ef6ff724a6b1e86098611e09c303134626"
    "eb76e1c9fe910101c6972c8fe0993fb0b21ea99c7affc0e33a0ac64f941954b"
)
PLAYERS = ["Ask", "Embla", "Frey", "Gerd"]
MEMORY = "4G"
STEP_SECONDS = 20
RING = 20
# A raid looks for room for its next wave for up to 60 seconds.
QUIET_SECONDS = 75
LEAST_MINUTES = 30
LOGGED_IN = r"logged in with entity id \d+ at \(([-\d.]+), ([-\d.]+), ([-\d.]+)\)"
READ_SECONDS = 600
# A tick has 50 ms.
SLOW_TICK = 50.0
FOES = [
    "minecraft:zombie",
    # What a zombie turns into in water.
    "minecraft:drowned",
    "minecraft:skeleton",
    {"id": "graveyard:ghoul", "required": False},
    {"id": "mineheim_wilds:skovhorn", "required": False},
]
# Every tick each fighter turns to the nearest foe, which Carpet's players cannot do themselves.
AIM = """
execute as @a[tag=fighter] at @s if entity @e[type=#playtest:foes,distance=..32] run \
rotate @s facing entity @e[type=#playtest:foes,sort=nearest,limit=1,distance=..32] eyes
""".strip()


class Failed(Exception):
    pass


class Server:
    def __init__(self):
        self.log = SERVER / "playtest.log"
        self.process = subprocess.Popen(
            ["java", f"-Xmx{MEMORY}", "-jar", "server.jar", "nogui"],
            cwd=SERVER,
            stdin=subprocess.PIPE,
            stdout=self.log.open("w"),
            stderr=subprocess.STDOUT,
            text=True,
        )

    def text(self, start=0):
        return self.log.read_text(encoding="utf-8", errors="replace")[start:]

    def send(self, command):
        if self.process.poll() is not None:
            raise Failed(f"the server stopped with status {self.process.returncode}")
        self.process.stdin.write(command + "\n")
        self.process.stdin.flush()

    def wait_for(self, pattern, start, seconds):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            found = re.search(pattern, self.text(start))
            if found:
                return found
            if self.process.poll() is not None:
                raise Failed(f"the server stopped with status {self.process.returncode}")
            time.sleep(0.25)
        raise Failed(f"no answer like {pattern!r} within {seconds} s")

    def ask(self, command, pattern, seconds=60):
        start = len(self.text())
        self.send(command)
        return self.wait_for(pattern, start, seconds)

    def count(self, selector):
        found = self.ask(f"execute if entity {selector}", r"Test passed(?:\. Count: (\d+))?|Test failed")
        return int(found.group(1) or 1) if "passed" in found.group(0) else 0

    def on_the_ground(self, item):
        """How many of an item lie about, counting each stack in full."""
        lying = f'@e[type=item,nbt={{Item:{{id:"{item}"}}}}]'
        if not self.count(lying):
            return 0
        start = len(self.text())
        self.send(f"execute as {lying} run data get entity @s Item.count")
        self.ask("seed", r"Seed: ")
        return sum(map(int, re.findall(r"has the following entity data: (\d+)", self.text(start))))

    def live_classes(self):
        """The bytes each class still holds after a full collection."""
        subprocess.run(["jcmd", str(self.process.pid), "GC.run"], check=True, capture_output=True, timeout=120)
        histogram = subprocess.run(
            ["jcmd", str(self.process.pid), "GC.class_histogram"],
            check=True,
            capture_output=True,
            text=True,
            timeout=120,
        ).stdout
        rows = re.findall(r"^\s*\d+:\s+\d+\s+(\d+)\s+(\S+)", histogram, re.MULTILINE)
        held = {}
        for size, name in rows:
            held[name] = held.get(name, 0) + int(size)
        return held

    def tick_milliseconds(self):
        return float(self.ask("tick query", r"Average time per tick: ([\d.]+)").group(1))


def report(line):
    print("PLAYTEST " + line, flush=True)


def install():
    carpet = SERVER / "mods" / "carpet.jar"
    with urllib.request.urlopen(CARPET, timeout=60) as response:
        data = response.read()
    if hashlib.sha512(data).hexdigest() != CARPET_SHA512:
        raise Failed("Carpet is not the file it was")
    carpet.write_bytes(data)
    pack = SERVER / "world" / "datapacks" / "playtest"
    files = {
        "pack.mcmeta": {"pack": {"description": "Playtest", "min_format": [101, 0], "max_format": [101, 99]}},
        "data/playtest/tags/entity_type/foes.json": {"values": FOES},
        "data/minecraft/tags/function/tick.json": {"values": ["playtest:aim"]},
    }
    for name, content in files.items():
        path = pack / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(content))
    aim = pack / "data/playtest/function/aim.mcfunction"
    aim.parent.mkdir(parents=True, exist_ok=True)
    aim.write_text(AIM + "\n")


def arm(server, name):
    server.send(f"player {name} stop")
    server.send(f"gamemode survival {name}")
    server.send(f"tag {name} add fighter")
    for slot, item in {
        "armor.head": "iron_helmet",
        "armor.chest": "iron_chestplate",
        "armor.legs": "iron_leggings",
        "armor.feet": "iron_boots",
        "hotbar.0": "iron_sword",
    }.items():
        server.send(f"item replace entity {name} {slot} with {item}")
    server.send(f"player {name} hotbar 1")


def bring_back(server):
    """Carpet's players leave when they die. Returns those who had to come back."""
    fallen = [name for name in PLAYERS if not server.count(f"@a[name={name}]")]
    for name in fallen:
        server.ask(f"player {name} spawn in survival", rf"{name} joined the game")
    return fallen


def attack(server, name):
    server.send(f"player {name} attack interval 14")
    server.send(f"player {name} move forward")


def fight(server, start, foes, spoils, least, seconds):
    """Has everyone fight until no foe has been about for a while, and says how it went."""
    bring_back(server)
    for name in PLAYERS:
        arm(server, name)
        server.send(f"clear {name} {spoils}")
    command, started = start
    for _ in range(12):
        # The land around players who just joined may still be loading.
        if re.search(started, server.ask(command, rf"{started}|No raid can start").group(0)):
            break
        time.sleep(5)
    else:
        raise Failed("it could not start")
    began = time.monotonic()
    met = quiet = None
    deaths = 0
    while time.monotonic() - began < seconds:
        time.sleep(1)
        for name in bring_back(server):
            deaths += 1
            arm(server, name)
            if met and not quiet:
                attack(server, name)
        if server.count(foes):
            if not met or quiet:
                # Not before, or they would have walked off by the time the foes come.
                for name in PLAYERS:
                    attack(server, name)
            met, quiet = True, None
        elif met:
            if not quiet:
                quiet = time.monotonic()
                for name in PLAYERS:
                    server.send(f"player {name} stop")
            if time.monotonic() - quiet > QUIET_SECONDS:
                break
    else:
        raise Failed(f"the fight was not over after {seconds} s" if met else "no foe came")
    for name in PLAYERS:
        server.send(f"player {name} stop")
    won = server.on_the_ground(spoils)
    for name in PLAYERS:
        found = server.ask(f"clear {name} {spoils} 0", r"Found (\d+) matching|No items were found")
        won += int(found.group(1) or 0)
    if won < least:
        raise Failed(f"it ended after {quiet - began:.0f} s and {deaths} deaths with {won} {spoils}, not {least}")
    return f"won after {quiet - began:.0f} s with {deaths} deaths, {won} {spoils} in all"


def raid(server):
    server.send("time set 13000")
    how = fight(
        server,
        (f"execute at {PLAYERS[0]} run mineheim raid start meadows", "The raiders are on their way"),
        "@e[type=#playtest:foes]",
        "minecraft:raw_copper",
        # What one defender gets at least, since others may be on their way back from a death.
        6,
        900,
    )
    server.ask("mineheim raid stop", "There is no raid to stop")
    report(f"raid with {len(PLAYERS)} players: {how}")


def ring(server, x, y, z):
    """Lays a walled floor around where players appear, since these ones walk into any water."""
    west, east, north, south = x - RING, x + RING, z - RING, z + RING
    server.send(f"fill {west} {y - 1} {north} {east} {y - 1} {south} stone")
    server.send(f"fill {west} {y} {north} {east} {y + 9} {south} air")
    for corners in (
        f"{west} {y} {north} {east} {y + 3} {north}",
        f"{west} {y} {south} {east} {y + 3} {south}",
        f"{west} {y} {north} {west} {y + 3} {south}",
        f"{east} {y} {north} {east} {y + 3} {south}",
    ):
        server.send(f"fill {corners} stone_bricks")


def boss(server):
    server.send("time set 1000")
    where = server.ask("execute in overworld run player Probe spawn in spectator", LOGGED_IN)
    server.send("player Probe kill")
    x, y, z = (math.floor(float(number)) for number in where.groups())
    ring(server, x, y, z)
    bring_back(server)
    for name in PLAYERS:
        server.send(f"tp {name} {x} {y} {z}")
    how = fight(
        server,
        (f"summon mineheim_wilds:skovhorn {x + 8} {y} {z}", "Summoned new"),
        "@e[type=mineheim_wilds:skovhorn]",
        "mineheim_wilds:hard_antler",
        3 * len(PLAYERS),
        900,
    )
    report(f"boss with {len(PLAYERS)} players: {how}")


def roam(server, minutes):
    """Flies everyone out over new land, each their own way, and reads the memory as they go."""
    bring_back(server)
    for name in PLAYERS:
        server.send(f"tag {name} remove fighter")
        server.send(f"gamemode spectator {name}")
    readings = []
    began = time.monotonic()
    step = 0
    next_reading = began
    while time.monotonic() - began < minutes * 60:
        step += 1
        for index, name in enumerate(PLAYERS):
            turn = step * 0.15 + index * math.tau / len(PLAYERS)
            far = 300 + step * 12
            server.send(f"tp {name} {math.cos(turn) * far:.0f} 140 {math.sin(turn) * far:.0f}")
        time.sleep(STEP_SECONDS)
        if time.monotonic() >= next_reading:
            ticks = server.tick_milliseconds()
            held = server.live_classes()
            if len(readings) == 1:
                # The first reading is of a server that has only just started.
                settled = held
            readings.append((sum(held.values()) / 2**20, ticks))
            report(
                f"roaming for {(time.monotonic() - began) / 60:.0f} min: "
                f"{readings[-1][0]:.0f} MB in use of {MEMORY}, {ticks:.1f} ms a tick"
            )
            next_reading += READ_SECONDS
    grown = sorted(((size - settled.get(name, 0), name) for name, size in held.items()), reverse=True)
    for size, name in grown[:25]:
        report(f"grew by {size / 2**20:.1f} MB: {name}")
    return readings


def main():
    minutes = int(sys.argv[1]) if len(sys.argv) > 1 else 120
    if minutes < LEAST_MINUTES:
        sys.exit(f"roam for at least {LEAST_MINUTES} minutes: less says nothing about memory")
    install()
    server = Server()
    failures = []
    try:
        server.wait_for(r"Done \(", 0, 600)
        for command in (
            # Carpet's players swing at whoever stands before them.
            "gamerule pvp false",
            "gamerule spawn_monsters false",
            "difficulty normal",
        ):
            server.send(command)
        for name in PLAYERS:
            server.ask(f"player {name} spawn in survival", rf"{name} joined the game")
        for part in (raid, boss):
            try:
                part(server)
            except Failed as failure:
                failures.append(f"{part.__name__}: {failure}")
                report(f"{part.__name__}: FAILED, {failure}")
                server.send("mineheim raid stop")
                server.send("kill @e[type=#playtest:foes]")
        readings = roam(server, minutes)
        third = len(readings) // 3
        early = max(memory for memory, _ in readings[:third + 1])
        late = min(memory for memory, _ in readings[-third:])
        if late > early * 1.25:
            failures.append(f"memory grew from {early:.0f} to {late:.0f} MB")
        slow = sorted(ticks for _, ticks in readings)[len(readings) // 2]
        if slow > SLOW_TICK:
            failures.append(f"a tick took {slow:.0f} ms")
        server.send("stop")
        if server.process.wait(180) != 0:
            failures.append(f"the server exited with status {server.process.returncode}")
    except (Failed, subprocess.SubprocessError) as failure:
        failures.append(str(failure))
    finally:
        if server.process.poll() is None:
            server.process.kill()
            server.process.wait()
    errors = {}
    for line in server.text().splitlines():
        found = re.search(r"/ERROR\][^:]*: ?(.{0,140})|^([\w.]+(?:Exception|Error)): ?(.{0,100})", line)
        if found:
            key = re.sub(r"[-\d.]+", "#", " ".join(filter(None, found.groups())))
            errors[key] = errors.get(key, 0) + 1
    for error, times in sorted(errors.items(), key=lambda pair: -pair[1])[:12]:
        report(f"logged {times} times: {error}")
    for failure in failures:
        report(f"FAILED: {failure}")
    if failures:
        sys.exit(1)
    report("server: works")


if __name__ == "__main__":
    main()
