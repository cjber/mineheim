package dev.cjber.mineheim.capture;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The film's shots of what comes for the player: the sea serpent, Skovhorn and a night raid, and the
 * longhouse going up. The pack does each of them itself. A shot only sets the place and the hour, and
 * waits for the moment.
 */
@SuppressWarnings("UnstableApiUsage")
final class WildsFilm {
  /** The deep water west of the homestead. */
  private static final double SEA_X = 2822.5;

  private static final double SEA_Z = 1815.5;

  private final Captures captures;
  private final ClientGameTestContext context;
  private final Film film;
  private final TestInput input;

  /** What the camera looks at, which follows its subject a little late, as a hand would. */
  private Vec3 gaze;

  /** Which way a shot faces along the ground, set once as it begins. */
  private Vec3 line;

  WildsFilm(Captures captures, ClientGameTestContext context, Film film) {
    this.captures = captures;
    this.context = context;
    this.film = film;
    this.input = context.getInput();
  }

  void shoot(String shot) {
    switch (shot) {
      // A small boat in a storm, and what is behind it.
      case "boat" -> {
        launch("oak_boat", 12650);
        film.scene(
            shot,
            168,
            (mc, frame) -> {
              Vec3 boat = mc.player.position();
              double near = 6.5 - 2.5 * frame / 168;
              return Film.View.at(boat.add(near, 1.9, 0.8), boat.add(0, 1.2, 0), 64);
            },
            () -> serpentIs("CIRCLE", 60),
            null);
      }
      // Straight down on the boat, and the length of the serpent around it.
      case "shadow" -> {
        launch("oak_boat", 11000);
        film.scene(
            shot,
            192,
            (mc, frame) ->
                new Film.View(mc.player.position().add(0, 34 - frame * 0.06, 0), frame * 0.12f, 90, 58),
            () -> serpentIs("CIRCLE", 60),
            null);
      }
      // It comes up between the boat and the setting sun, seen from the water on the near side.
      case "rise" -> {
        launch("oak_boat", 12650);
        film.scene(
            shot,
            200,
            (mc, frame) -> beside(mc, -4.6, 1.2, 0.6, 72),
            () -> risesInTheWest(8),
            frame -> aimAt(WildsFilm::serpent, 0.4));
      }
      // The same along the side of a cog, whose mast gives its height.
      case "mast" -> {
        launch("shippy-ships:spruce_cog", 12650);
        film.scene(
            shot, 220, (mc, frame) -> beside(mc, 5.5, 10, 0.9, 78), () -> risesInTheWest(8), null);
      }
      // Over the player's shoulder into its jaws, and the shield that meets them.
      case "jaws" -> {
        launch("oak_boat", 12650);
        film.scene(
            shot,
            140,
            (mc, frame) -> {
              Entity serpent = serpent(mc);
              return serpent == null ? resting(mc) : behind(mc, serpent.position(), 2.6, 1.1, 0.5, 86);
            },
            () -> serpentIs("WATCH", 0),
            frame -> {
              aimAt(WildsFilm::serpent, 0.4);
              guard(frame, 140);
            });
      }
      // The offering laid on the stone, and the stag that answers it.
      case "offering" -> {
        BlockPos stone = altar();
        film.scene(
            shot,
            210,
            (mc, frame) -> {
              Vec3 middle = Vec3.atBottomCenterOf(stone);
              Vec3 eye =
                  middle.add(line.scale(6.2 - frame * 0.006)).add(across(line).scale(1.6)).add(0, 0.9, 0);
              Entity stag = nearest(mc, entity -> named(entity, "skovhorn"));
              return Film.View.at(
                  eye, follow(stag == null ? middle.add(0, 3, 0) : stag.position().add(0, 2.6, 0)), 76);
            },
            () -> true,
            frame -> {
              if (frame == 40) {
                film.click(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
              }
            });
      }
      // The stag at the player's feet: its roar from close by, looking up at it.
      case "stag" -> {
        call(altar());
        film.scene(
            shot,
            90,
            (mc, frame) -> {
              Entity stag = nearest(mc, entity -> named(entity, "skovhorn"));
              if (stag == null) {
                return resting(mc);
              }
              return Film.View.at(
                  stag.position().add(line.scale(2.6)).add(across(line).scale(-3.2)).add(0, 0.4, 0),
                  follow(stag.position().add(0, 2.8, 0)),
                  78);
            },
            () -> true,
            null);
      }
      // The fight from behind the player, who holds the shield up.
      case "charge" -> {
        BlockPos stone = altar();
        call(stone);
        // Far enough off for it to charge, with the stone out of its way.
        Vec3 far = Vec3.atBottomCenterOf(stone).add(line.scale(8)).add(across(line).scale(12));
        captures.run(
            "tp @a %s %d %s"
                .formatted(far.x, captures.top(Mth.floor(far.x), Mth.floor(far.z)) + 1, far.z));
        film.scene(
            shot,
            340,
            (mc, frame) -> {
              Entity stag = nearest(mc, entity -> named(entity, "skovhorn"));
              return stag == null ? resting(mc) : behind(mc, stag.position(), 3.6, 0.6, 1.2, 78);
            },
            () -> true,
            frame -> {
              aimAt(mc -> nearest(mc, entity -> named(entity, "skovhorn")), 1.6);
              guard(frame, 340);
            });
      }
      // The last wave of a raid runs at the homestead, seen by whoever they run at.
      case "horde" -> {
        door(12600);
        raid();
        film.scene(
            shot,
            170,
            (mc, frame) -> {
              Entity foe = nearest(mc, WildsFilm::bearsBanner);
              if (foe == null) {
                return resting(mc);
              }
              Vec3 way = flat(mc.player.position().subtract(foe.position()));
              line = gaze == null ? way : flat(line.scale(6).add(way));
              Vec3 lead = follow(foe.position().add(0, 1.3, 0));
              return Film.View.at(lead.add(line.scale(5.5)).add(0, -0.6, 0), lead.add(0, 0.7, 0), 78);
            },
            () -> foeWithin(30),
            null);
      }
      // It breaks on the players before the door, seen from the side.
      case "wall" -> {
        door(12600);
        raid();
        film.scene(
            shot,
            300,
            (mc, frame) -> {
              Vec3 hob = follow(mc.player.position());
              return Film.View.at(hob.add(3.4, 2.1, 0.9), hob.add(-5, 0.9, 0), 78);
            },
            () -> foeWithin(8),
            frame -> {
              aimAt(mc -> nearest(mc, WildsFilm::hostile), 1.4);
              // A blow whenever one is ready, the shield up between them.
              if (frame % 16 == 0) {
                input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
              } else if (frame % 16 == 2) {
                film.click(GLFW.GLFW_MOUSE_BUTTON_LEFT);
              } else if (frame % 16 == 4) {
                input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
              }
            });
      }
      // The longhouse goes up from the bare bank, course by course.
      case "raise" -> {
        captures.run("gamemode spectator @a", "kill @e[tag=raider]", "time set 12100");
        List<Homestead.Placed> courses = captures.takeDown();
        int frames = 264;
        film.scene(
            shot,
            frames,
            (mc, frame) -> {
              // Round from the long side to the gable and its dragon.
              double turn = 1.15 - 0.75 * frame / frames;
              Vec3 middle = new Vec3(Homestead.WEST + 5, Homestead.FLOOR + 6, Homestead.RIDGE);
              double back = 24 + 4.0 * frame / frames;
              return Film.View.at(
                  middle.add(-Math.cos(turn) * back, 1 + frame * 0.012, Math.sin(turn) * back), middle, 66);
            },
            () -> true,
            frame -> {
              int built = frames - 40;
              if (frame % 3 != 0 || frame >= built) {
                return;
              }
              captures.put(
                  courses.subList(
                      courses.size() * frame / built, courses.size() * Math.min(frame + 3, built) / built));
              // Its blocks are drawn on other threads, which start over when more come too soon.
              context.waitTicks(10);
            });
      }
      default -> throw new IllegalArgumentException("no shot named " + shot);
    }
  }

  // The sea

  /** Puts the player in a vessel on deep water, with a serpent under it. */
  private void launch(String vessel, int time) {
    Film.calm = true;
    captures.run(
        "gamemode spectator @a",
        "tp @a %s 66 %s".formatted(SEA_X, SEA_Z),
        "time set " + time,
        "weather thunder");
    captures.drawn();
    boolean cog = vessel.endsWith("cog");
    captures.run(
        "kill @e[type=!player]",
        "summon %s %s 63 %s {Tags:[vessel],Rotation:[%sf,0f]%s}"
            .formatted(
                vessel,
                SEA_X,
                SEA_Z,
                cog ? 0 : -90,
                cog ? ",OpenSail:0f,SailColor:0,SailPattern:4,PatternColor:14" : ""),
        "gamemode survival @a",
        "clear @a",
        "effect give @a resistance infinite 2 true");
    captures.dress();
    captures.run("item replace entity @a hotbar.0 with iron_axe");
    context.waitTicks(10);
    captures.run(
        "ride @p mount @e[tag=vessel,limit=1]",
        "summon mineheim_wilds:serpent %s 50 %s".formatted(SEA_X - 14, SEA_Z));
    context.waitTicks(5);
  }

  private static Entity serpent(Minecraft mc) {
    return nearest(mc, entity -> named(entity, "serpent"));
  }

  /** Whether the serpent has been doing this for some ticks. */
  private boolean serpentIs(String state, int ticks) {
    boolean now =
        context.computeOnClient(
            mc -> {
              Entity serpent = serpent(mc);
              try {
                return serpent != null
                    && state.equals(serpent.getClass().getMethod("state").invoke(serpent).toString());
              } catch (ReflectiveOperationException changed) {
                throw new IllegalStateException(changed);
              }
            });
    held = now ? held + 1 : 0;
    return held > ticks;
  }

  private int held;

  /** Whether the serpent has come up toward the sunset. One that rises elsewhere is sent for again. */
  private boolean risesInTheWest(int ticks) {
    if (!serpentIs("RISE", ticks)) {
      return false;
    }
    boolean west =
        context.computeOnClient(
            mc -> {
              Vec3 way = flat(serpent(mc).position().subtract(mc.player.position()));
              return way.x < -0.8;
            });
    if (!west) {
      captures.run(
          "kill @e[type=mineheim_wilds:serpent]",
          "summon mineheim_wilds:serpent %s 50 %s".formatted(SEA_X - 14, SEA_Z));
      line = null;
    }
    return west;
  }

  /**
   * Low over the water near the vessel, so far out toward the serpent and so far along the hull, with
   * its head above it.
   */
  private Film.View beside(Minecraft mc, double out, double along, double up, double fov) {
    Entity vessel = mc.player.getVehicle() == null ? mc.player : mc.player.getVehicle();
    Entity serpent = serpent(mc);
    if (serpent == null) {
      return resting(mc);
    }
    Vec3 way = flat(serpent.position().subtract(vessel.position()));
    if (!serpentIsClose(serpent, vessel)) {
      line = way;
    }
    Vec3 middle = vessel.position().add(0, 1.2, 0);
    return Film.View.at(
        vessel.position().add(line.scale(out)).add(across(line).scale(along)).add(0, up, 0),
        follow(middle.lerp(serpent.position().add(0, 0.6, 0), 0.6)),
        fov);
  }

  /** Once it stands beside the hull the camera keeps to its side. */
  private boolean serpentIsClose(Entity serpent, Entity vessel) {
    return line != null && serpent.getY() > vessel.getY() - 3;
  }

  // The altar

  /** Stands the player before the stone of the nearest Meadows altar with an offering in hand. */
  private BlockPos altar() {
    captures.run("gamemode spectator @a", "time set 12500");
    BlockPos stone = captures.clearAltar();
    Direction skull = captures.skullOf(stone);
    line = skull.getOpposite().getUnitVec3();
    Vec3 stand = Vec3.atBottomCenterOf(stone).add(line.scale(2.4));
    captures.run(
        "gamemode survival @a",
        "clear @a",
        "effect give @a resistance infinite 2 true",
        Captures.look(
            stand.x,
            captures.top(Mth.floor(stand.x), Mth.floor(stand.z)) + 1,
            stand.z,
            stone.getX() + 0.5,
            stone.getY() + 0.6,
            stone.getZ() + 0.5));
    captures.dress();
    captures.run(
        "item replace entity @a hotbar.0 with leather 8", "item replace entity @a hotbar.1 with iron_axe");
    captures.select(0);
    return stone;
  }

  /** Lays the offering, and waits for the boss it calls. */
  private void call(BlockPos stone) {
    captures.drawn();
    input.pressKey(options -> options.keyUse);
    context.waitTicks(3);
    captures.select(1);
    if (!context.computeOnClient(mc -> nearest(mc, entity -> named(entity, "skovhorn")) != null)) {
      throw new IllegalStateException("the offering on " + stone + " called no boss");
    }
  }

  // The homestead at night

  /** The player and two of the crew in the yard before the longhouse door. */
  private void door(int time) {
    double x = Homestead.WEST - 7;
    double z = Homestead.RIDGE + 0.5;
    int y = Homestead.FLOOR + 1;
    line = new Vec3(-1, 0, 0);
    captures.run(
        "kill @e[type=item]",
        "kill @e[tag=raider]",
        "time set " + time,
        "gamemode survival @a",
        "clear @a",
        "effect give @a resistance infinite 2 true",
        Captures.look(x, y, z, x - 8, y + 1.2, z));
    captures.dress();
    captures.run("item replace entity @a hotbar.0 with iron_axe");
    captures.select(0);
    captures.crew(x, y, z);
  }

  /** Starts a raid and sees its first two waves off. */
  private void raid() {
    captures.run("execute at @p run mineheim raid start meadows");
    for (int wave = 1; wave <= 3; wave++) {
      for (int waited = 0; !foeWithin(64); waited++) {
        if (waited == 1200) {
          throw new IllegalStateException("wave " + wave + " of the raid did not come");
        }
        context.waitTick();
      }
      if (wave < 3) {
        captures.run("kill @e[type=!player,type=!mannequin,type=!item,distance=0..]");
        context.waitTicks(30);
      }
    }
  }

  private static boolean hostile(Entity entity) {
    return entity instanceof Enemy;
  }

  private static boolean bearsBanner(Entity entity) {
    return hostile(entity)
        && ((LivingEntity) entity).getItemBySlot(EquipmentSlot.HEAD).is(ItemTags.BANNERS);
  }

  private boolean foeWithin(double blocks) {
    return context.computeOnClient(
        mc -> {
          Entity foe = nearest(mc, WildsFilm::hostile);
          return foe != null && foe.distanceTo(mc.player) < blocks;
        });
  }

  // Cameras and hands

  private static boolean named(Entity entity, String name) {
    return EntityType.getKey(entity.getType()).toString().equals("mineheim_wilds:" + name);
  }

  private static Entity nearest(Minecraft mc, Predicate<Entity> wanted) {
    return StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
        .filter(entity -> !(entity instanceof LivingEntity living) || living.isAlive())
        .filter(wanted)
        .min(Comparator.comparingDouble(mc.player::distanceToSqr))
        .orElse(null);
  }

  private static Vec3 flat(Vec3 way) {
    return way.multiply(1, 0, 1).normalize();
  }

  private static Vec3 across(Vec3 way) {
    return new Vec3(-way.z, 0, way.x);
  }

  private Vec3 follow(Vec3 to) {
    gaze = gaze == null || gaze.distanceTo(to) > 24 ? to : gaze.lerp(to, 0.14);
    return gaze;
  }

  /** The player from the front, until the subject of the shot is there. */
  private static Film.View resting(Minecraft mc) {
    Vec3 hob = mc.player.position();
    return Film.View.at(hob.add(6, 1.6, 0), hob.add(0, 1.2, 0), 64);
  }

  /** Over the player's shoulder at a subject. */
  private Film.View behind(
      Minecraft mc, Vec3 subject, double back, double beside, double up, double fov) {
    Vec3 eyes = mc.player.getEyePosition();
    Vec3 way = flat(subject.subtract(eyes));
    line = line == null ? way : flat(line.scale(4).add(way));
    return Film.View.at(
        eyes.add(line.scale(-back)).add(across(line).scale(beside)).add(0, up, 0),
        follow(eyes.lerp(subject.add(0, 1.6, 0), 0.7)),
        fov);
  }

  private void aimAt(java.util.function.Function<Minecraft, Entity> subject, double up) {
    Vec3 at =
        context.computeOnClient(
            mc -> {
              Entity entity = subject.apply(mc);
              return entity == null ? null : entity.position().add(0, up, 0);
            });
    if (at != null) {
      film.aim(at.x, at.y, at.z, 0.5f);
    }
  }

  /** Holds the shield up for the length of a shot. */
  private void guard(int frame, int frames) {
    if (frame == 0) {
      input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    } else if (frame == frames - 1) {
      input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    }
  }
}
