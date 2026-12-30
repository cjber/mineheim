package dev.cjber.mineheim.capture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleFunction;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Films the trailer, one shot per run (CAPTURE_FILM names it). A view shot flies the camera along a
 * path with the HUD hidden; a play shot is first person with the HUD, the player moved by the same key
 * and mouse input a person gives. A frame is saved for every game tick, so a shot plays back smoothly
 * at {@link #FPS} however slowly the machine draws it. scripts/film.sh encodes the frames and cuts the
 * shots together.
 */
@SuppressWarnings("UnstableApiUsage")
public final class Film {
  /**
   * The shader's clock in nanoseconds, or -1 for the real time. While filming it moves one frame of the
   * film per tick, so water and clouds move at the film's pace rather than the machine's. Read by
   * IrisTimerMixin.
   */
  public static volatile long shaderClock = -1;

  /** Where the camera is while a shot sees the player from outside, or null. Read by CameraMixin. */
  public static volatile View outside;

  /** Whether the sky stays clear to the eye while a storm is what keeps a serpent hunting by day. */
  static boolean calm;

  private static final int FPS = 24;
  private static final long FRAME_NANOS = 1_000_000_000L / FPS;
  /** Frames drawn on a shot's first pose before it rolls, for the shader's exposure to settle. */
  private static final int SETTLE = 48;
  /** Frames taken but not yet written, past which the test waits for the writers. */
  private static final int BACKLOG = 24;
  private static final Field RESIDUAL = residual();

  private final Captures captures;
  private final ClientGameTestContext context;
  private final ExecutorService writers =
      Executors.newFixedThreadPool(
          4,
          job -> {
            Thread thread = new Thread(job, "film-writer");
            thread.setDaemon(true);
            return thread;
          });
  private final AtomicInteger backlog = new AtomicInteger();
  private final AtomicReference<Exception> failure = new AtomicReference<>();
  private final TestInput input;

  Film(Captures captures, ClientGameTestContext context) {
    this.captures = captures;
    this.context = context;
    this.input = context.getInput();
  }

  /** The nearest living zombie: the point to aim at, how far off it is and how charged a swing is. */
  private record Foe(double x, double y, double z, double distance, float charge) {}

  /** The eye of a camera outside the player, the way it faces and its field of view. */
  public record View(Vec3 eye, float yaw, float pitch, float fov) {
    static View at(Vec3 eye, Vec3 at, double fov) {
      Vec3 way = at.subtract(eye);
      return new View(
          eye,
          (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
          (float) Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance())),
          (float) fov);
    }
  }

  /** Where a camera is at a frame of a shot. It is asked on the client thread. */
  interface Operator {
    View at(Minecraft mc, int frame);
  }

  /** Where the eyes are and the point they look at. */
  private record Pose(double x, double y, double z, double atX, double atY, double atZ) {
    Pose toward(Pose to, double t) {
      return new Pose(
          x + (to.x - x) * t,
          y + (to.y - y) * t,
          z + (to.z - z) * t,
          atX + (to.atX - atX) * t,
          atY + (to.atY - atY) * t,
          atZ + (to.atZ - atZ) * t);
    }
  }

  /** Films a shot, upright for a phone when its name ends in -tall. */
  void shoot(String name) {
    String shot = name.replaceFirst("-tall$", "");
    captures.shaders(true);
    captures.run("gamemode spectator @a", "weather clear");
    context.runOnClient(
        mc -> {
          mc.options.hideGui = true;
          // Flying changes the field of view; every shot keeps the one it sets.
          mc.options.fovEffectScale().set(0.0);
        });
    if (name.equals(shot)) {
      input.resizeWindow(1920, 1080);
    } else {
      input.resizeWindow(1080, 1920);
    }
    switch (shot) {
      // Low over the fjord at sunset, toward the longhouse and the cog at its jetty.
      case "fjord" ->
          fly(shot, 12200, 50, 216,
              new Pose(2997, 75, 1887, 2952, 77, 1807),
              new Pose(2977, 67.5, 1858, 2950, 75.5, 1809));
      // Aboard the cog at sunset: out past the end of the jetty, then a look over the side at the sun
      // going down on the water.
      case "sail" -> {
        play(12200);
        captures.dress();
        captures.run(
            Captures.look(Homestead.JETTY + 1.5, Homestead.DECK + 1, Homestead.JETTY_END - 3.5,
                Homestead.JETTY + 6.5, Homestead.DECK + 2, Homestead.JETTY_END + 20),
            "ride @p mount @e[type=shippy-ships:spruce_cog,limit=1,sort=nearest]");
        context.waitTicks(5);
        if (!context.computeOnClient(mc -> mc.player.getVehicle() != null)) {
          throw new IllegalStateException("film sail: the player did not board the cog");
        }
        // Over the bow, the horizon a little above the middle of the frame.
        aim(Homestead.JETTY + 6.5, Homestead.DECK, Homestead.JETTY_END + 40, 1f);
        prepare(null);
        roll(shot, 216, null,
            frame -> {
              if (frame == 0) {
                input.holdKey(options -> options.keyUp);
              }
              // Once the sail fills and hides the bow, out to starboard, where the sun sets.
              if (frame >= 48) {
                Vec3 eye = context.computeOnClient(mc -> mc.player.getEyePosition());
                aim(eye.x - 40, eye.y - 4, eye.z + 25, 0.04f);
              }
            });
        input.releaseKey(options -> options.keyUp);
      }
      // Copper dug by torchlight from a vein in the Black Forest, the tier of the world that holds
      // it: in to the vein, then each block of ore in reach mined in turn.
      case "dig" -> {
        Captures.CopperView vein = captures.copper();
        play(12500);
        captures.run(
            "clear @a",
            "item replace entity @a hotbar.0 with copper_pickaxe",
            "item replace entity @a hotbar.1 with torch 16",
            "item replace entity @a hotbar.2 with bread 5");
        captures.dress();
        BlockPos stand = vein.stand();
        Vec3 at = vein.target();
        captures.run(
            Captures.look(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, at.x, at.y, at.z));
        prepare(null);
        AtomicReference<BlockPos> ore = new AtomicReference<>();
        AtomicInteger dug = new AtomicInteger();
        boolean[] walking = {false};
        boolean[] swinging = {false};
        roll(shot, 216, null,
            frame -> {
              BlockPos last = ore.get();
              if (last != null
                  && !context.computeOnClient(
                      mc -> mc.level.getBlockState(last).is(BlockTags.COPPER_ORES))) {
                dug.incrementAndGet();
                ore.set(null);
              }
              if (ore.get() == null) {
                ore.set(context.computeOnClient(Film::oreInReach));
              }
              BlockPos next = ore.get();
              // Until the first block is in reach, walk in toward the vein.
              boolean walk = next == null && dug.get() == 0;
              if (walk != walking[0]) {
                if (walk) {
                  input.holdKey(options -> options.keyUp);
                } else {
                  input.releaseKey(options -> options.keyUp);
                }
                walking[0] = walk;
              }
              if (next == null) {
                aim(at.x, at.y, at.z, 0.08f);
              } else {
                aim(next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5, 0.25f);
              }
              boolean swing =
                  next != null
                      && context.computeOnClient(
                          mc -> mc.hitResult instanceof BlockHitResult hit
                              && hit.getType() == HitResult.Type.BLOCK
                              && hit.getBlockPos().equals(next));
              if (swing != swinging[0]) {
                if (swing) {
                  input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                } else {
                  input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                }
                swinging[0] = swing;
              }
            });
        input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        input.releaseKey(options -> options.keyUp);
        if (dug.get() == 0) {
          throw new IllegalStateException("film dig: no copper ore was mined");
        }
      }
      // A zombie at the stone ring at sunset: run at it and axe it down, the stamina bar draining,
      // then a look up at the portal it came from.
      case "fight" -> {
        BlockPos site = captures.ring();
        int gx = site.getX();
        int gy = site.getY();
        int gz = site.getZ();
        // The ring stands in woods: fell the open quarter out to where the player starts.
        String wood = " " + (gx - 16) + " " + (gy - 6) + " " + gz + " " + gx + " " + (gy + 40) + " "
            + (gz + 16) + " air replace #minecraft:";
        captures.run("fill" + wood + "logs", "fill" + wood + "leaves", "kill @e[type=item]");
        play(12600);
        captures.run(
            "clear @a",
            "item replace entity @a hotbar.0 with iron_axe",
            "item replace entity @a hotbar.1 with bread 7",
            "item replace entity @a hotbar.2 with baked_potato 7",
            "item replace entity @a hotbar.3 with cooked_salmon 7",
            "item replace entity @a hotbar.4 with iron_pickaxe",
            "item replace entity @a hotbar.5 with torch 32");
        captures.dress();
        double cx = gx + 0.5;
        double cz = gz + 0.5;
        // In from the open side of the ring, the zombie between the player and the portal.
        double way = Math.toRadians(135);
        double px = cx + 11 * Math.cos(way);
        double pz = cz + 11 * Math.sin(way);
        double foeX = cx + 6 * Math.cos(way);
        double foeZ = cz + 6 * Math.sin(way);
        int foeY = captures.top((int) Math.floor(foeX), (int) Math.floor(foeZ)) + 1;
        float foeYaw = (float) Math.toDegrees(Math.atan2(-(px - foeX), pz - foeZ));
        captures.run(
            Captures.look(px, captures.top((int) Math.floor(px), (int) Math.floor(pz)) + 1, pz,
                foeX, foeY + 1.6, foeZ),
            "summon zombie " + foeX + " " + foeY + " " + foeZ
                + " {NoAI:1b,PersistenceRequired:1b,CanPickUpLoot:0b,Rotation:[" + foeYaw + "f,0f],"
                + "equipment:{head:{id:\"minecraft:iron_helmet\"}}}");
        prepare(null);
        int[] swung = {-99};
        int[] down = {-1};
        boolean[] moving = {false};
        roll(shot, 168, null,
            frame -> {
              if (frame == 0) {
                captures.run("data merge entity @e[type=zombie,limit=1,sort=nearest] {NoAI:0b}");
                input.holdKey(options -> options.keyUp);
                input.holdKey(options -> options.keySprint);
                moving[0] = true;
              }
              Foe foe = foe();
              if (foe != null) {
                aim(foe.x(), foe.y(), foe.z(), 0.3f);
                if (moving[0] && foe.distance() < 2.4) {
                  input.releaseKey(options -> options.keyUp);
                  input.releaseKey(options -> options.keySprint);
                  moving[0] = false;
                } else if (!moving[0] && foe.distance() > 3.6) {
                  // Knocked back out of reach: step in after it.
                  input.holdKey(options -> options.keyUp);
                  moving[0] = true;
                }
                if (foe.distance() < 3 && foe.charge() >= 1 && frame - swung[0] > 8) {
                  click(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                  swung[0] = frame;
                }
              } else {
                if (down[0] < 0) {
                  down[0] = frame;
                  System.out.println("film fight: the zombie fell at frame " + frame);
                  input.releaseKey(options -> options.keyUp);
                  input.releaseKey(options -> options.keySprint);
                }
                // Up at the lit portal the zombie came from.
                aim(cx, gy + 4, cz, 0.05f);
              }
            });
        input.releaseKey(options -> options.keyUp);
        input.releaseKey(options -> options.keySprint);
        if (down[0] < 0 || !context.computeOnClient(mc -> mc.player.isAlive())) {
          throw new IllegalStateException("film fight: the zombie is still standing, or the player fell");
        }
      }
      // A dusk turn around the lit portal, across the side of the ring left open.
      case "stones" -> {
        BlockPos site = captures.ring();
        double cx = site.getX() + 0.5;
        double cy = site.getY() + 2.6;
        double cz = site.getZ() + 0.5;
        double eye = site.getY() + 5.2;
        film(shot, 12300, 55, 192,
            t -> {
              double angle = Math.toRadians(170 - 60 * t);
              return new Pose(
                  cx + 10.5 * Math.cos(angle), eye, cz + 10.5 * Math.sin(angle), cx, cy, cz);
            });
      }
      // Into the longhouse at night, down the hall to the fire and the crew beside it.
      case "hall" ->
          fly(shot, 15000, 55, 192,
              new Pose(Homestead.WEST + 1.4, Homestead.FLOOR + 2.5, Homestead.RIDGE + 0.5,
                  Homestead.HEARTH + 0.5, Homestead.FLOOR + 2.7, Homestead.RIDGE + 0.5),
              new Pose(Homestead.WEST + 5.6, Homestead.FLOOR + 2.8, Homestead.RIDGE + 0.5,
                  Homestead.HEARTH + 0.5, Homestead.FLOOR + 2.4, Homestead.RIDGE + 0.5));
      // Three foods eaten by the hearth at night, each filling a slot of the food bar.
      case "feast" -> {
        play(15000);
        captures.run(
            "clear @a",
            "give @a cooked_salmon 8",
            "give @a bread 8",
            "give @a baked_potato 8",
            Captures.look(Homestead.HEARTH - 3.5, Homestead.FLOOR + 1, Homestead.RIDGE + 0.5,
                Homestead.HEARTH + 0.5, Homestead.FLOOR + 1.7, Homestead.RIDGE + 0.5));
        prepare(null);
        roll(shot, 192, null,
            frame -> {
              // A helping every 52 frames: pick it, eat it, pause.
              int bite = frame - 12;
              if (bite < 0 || bite >= 156) {
                return;
              }
              int slot = bite / 52;
              switch (bite % 52) {
                case 0 -> {
                  // Down and up within the frame, as click() does.
                  input.holdKey(options -> options.keyHotbarSlots[slot]);
                  input.releaseKey(options -> options.keyHotbarSlots[slot]);
                }
                case 4 -> input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                case 44 -> input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                default -> {}
              }
            });
      }
      // Healing mead taken from a ready fermenter, the bottles picked up and drunk by the fire.
      case "brew" -> {
        play(15000);
        captures.fermenters();
        double floor = Homestead.FLOOR + 1;
        // The row between the benches and the fermenters on the north wall.
        double aisle = Homestead.RIDGE - 2.5;
        // The healing batch, the far end of the row.
        double fx = Homestead.HEARTH - 2.5;
        double fz = Homestead.RIDGE - 3.5;
        captures.run(
            "clear @a",
            Captures.look(Homestead.HEARTH + 0.5, floor, aisle, Homestead.HEARTH - 2, floor + 0.6, fz));
        prepare(null);
        roll(shot, 168, null,
            frame -> {
              if (frame >= 10 && frame < 50) {
                aim(fx, floor + 1, fz, 0.25f);
              } else if (frame >= 50) {
                aim(Homestead.HEARTH + 0.5, Homestead.FLOOR + 1.6, Homestead.RIDGE + 0.5, 0.1f);
              }
              switch (frame) {
                // An empty hand on a ready fermenter takes its batch out.
                case 20 -> click(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                // Up to the fermenter, where the bottles landed.
                case 30 -> input.holdKey(options -> options.keyUp);
                case 44 -> input.releaseKey(options -> options.keyUp);
                case 66 -> {
                  if (context.computeOnClient(mc -> mc.player.getMainHandItem().isEmpty())) {
                    throw new IllegalStateException(
                        "film brew: the mead was not picked up, the player at "
                            + context.computeOnClient(mc -> mc.player.position().toString()));
                  }
                }
                case 72 -> input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                case 114 -> input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                default -> {}
              }
            });
      }
      // Up and away from the jetty at sunset, over the homestead and its fjord.
      case "farewell" ->
          fly(shot, 12350, 50, 216,
              new Pose(2946, 65, 1840, 2953, 70, 1815),
              new Pose(2929, 92, 1865, 2952, 75, 1801));
      default -> new WildsFilm(captures, context, this).shoot(shot);
    }
    context.waitFor(mc -> backlog.get() == 0, 20 * 60 * 5);
    if (failure.get() != null) {
      throw new IllegalStateException("a frame was not written", failure.get());
    }
  }

  /** A shot along a straight line between two poses. */
  private void fly(String shot, int time, int fov, int frames, Pose from, Pose to) {
    film(shot, time, fov, frames, t -> from.toward(to, t));
  }

  private void film(String shot, int time, int fov, int frames, DoubleFunction<Pose> path) {
    captures.run("time set " + time);
    context.runOnClient(mc -> mc.options.fov().set(fov));
    prepare(path.apply(0));
    roll(shot, frames, path, null);
  }

  /** A play shot: first person in survival with the HUD, at a time of day. */
  private void play(int time) {
    captures.run("gamemode survival @a", "time set " + time);
    context.runOnClient(
        mc -> {
          mc.options.hideGui = false;
          mc.options.fov().set(70);
          mc.options.setCameraType(CameraType.FIRST_PERSON);
          mc.player.getInventory().setSelectedSlot(0);
        });
  }

  /** Turns the player a share of the way toward a point, as a hand on the mouse would. */
  void aim(double x, double y, double z, float rate) {
    context.runOnClient(
        mc -> {
          Vec3 eye = mc.player.getEyePosition();
          double dx = x - eye.x;
          double dy = y - eye.y;
          double dz = z - eye.z;
          float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
          float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
          mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()) * rate);
          mc.player.setXRot(mc.player.getXRot() + (pitch - mc.player.getXRot()) * rate);
          mc.player.yRotO = mc.player.getYRot();
          mc.player.xRotO = mc.player.getXRot();
        });
  }

  /**
   * A mouse click, down and up within the frame, which the game takes on its next tick. TestInput's
   * pressMouse waits a tick of its own, which the film would neither draw nor time.
   */
  void click(int button) {
    input.holdMouse(button);
    input.releaseMouse(button);
  }

  private Foe foe() {
    return context.computeOnClient(
        mc ->
            mc.level
                .getEntitiesOfClass(
                    LivingEntity.class,
                    mc.player.getBoundingBox().inflate(32),
                    entity -> entity.getType() == EntityType.ZOMBIE && entity.isAlive())
                .stream()
                .min(Comparator.comparingDouble(mc.player::distanceTo))
                .map(
                    zombie ->
                        new Foe(
                            zombie.getX(),
                            zombie.getY() + zombie.getBbHeight() * 0.75,
                            zombie.getZ(),
                            mc.player.distanceTo(zombie),
                            mc.player.getAttackStrengthScale(0.5f)))
                .orElse(null));
  }

  /** The copper ore in reach that the eyes can see, the one nearest the middle of the view. */
  private static BlockPos oreInReach(Minecraft mc) {
    Vec3 eye = mc.player.getEyePosition();
    Vec3 view = mc.player.getViewVector(1f);
    double reach = mc.player.blockInteractionRange() - 0.5;
    BlockPos centre = BlockPos.containing(eye);
    BlockPos best = null;
    double nearest = Double.MAX_VALUE;
    for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-5, -5, -5), centre.offset(5, 5, 5))) {
      Vec3 middle = Vec3.atCenterOf(pos);
      if (!mc.level.getBlockState(pos).is(BlockTags.COPPER_ORES) || eye.distanceTo(middle) > reach) {
        continue;
      }
      BlockHitResult hit =
          mc.level.clip(
              new ClipContext(
                  eye, middle, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
      double off = view.dot(middle.subtract(eye).normalize());
      if (hit.getBlockPos().equals(pos) && -off < nearest) {
        nearest = -off;
        best = pos.immutable();
      }
    }
    return best;
  }

  /**
   * A shot of the player from outside. The camera rolls once it has settled and what it waits for has
   * come about; each frame it goes where the operator says and the player is given its input.
   */
  void scene(String shot, int frames, Operator operator, BooleanSupplier ready, IntConsumer act) {
    context.runOnClient(
        mc -> {
          mc.options.hideGui = true;
          mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
          outside = operator.at(mc, 0);
        });
    captures.drawn();
    shaderClock = System.nanoTime();
    for (int i = 0; i < SETTLE || !ready.getAsBoolean(); i++) {
      if (i == 3000) {
        throw new IllegalStateException("film " + shot + ": what it waits for never came");
      }
      context.runOnClient(
          mc -> {
            outside = operator.at(mc, 0);
            advance(mc);
          });
      context.waitTick();
    }
    roll(shot, frames, null, operator, act);
  }

  /** Holds the first pose until the view is drawn and the shader has settled on it. */
  private void prepare(Pose first) {
    if (first != null) {
      context.runOnClient(mc -> place(mc, first, -1));
    }
    captures.drawn();
    shaderClock = System.nanoTime();
    for (int i = 0; i < SETTLE; i++) {
      context.runOnClient(
          mc -> {
            if (first != null) {
              place(mc, first, -1);
            }
            advance(mc);
          });
      context.waitTick();
    }
  }

  /**
   * Rolls a shot: each tick the camera takes the next pose of the path (or, with none, the player
   * moves on its own, given the input of the frame by the act) and the frame drawn for the tick before
   * is saved.
   */
  private void roll(String shot, int frames, DoubleFunction<Pose> path, IntConsumer act) {
    roll(shot, frames, path, null, act);
  }

  private void roll(
      String shot, int frames, DoubleFunction<Pose> path, Operator operator, IntConsumer act) {
    Path dir = FabricLoader.getInstance().getGameDir().resolve("film/" + shot);
    try {
      Files.createDirectories(dir);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    int[] now = {0};
    List<String> heard = new ArrayList<>();
    SoundEventListener ears = (sound, events, range) -> heard.add(hear(now[0], sound, range));
    context.runOnClient(mc -> mc.getSoundManager().addListener(ears));
    for (int i = 0; i <= frames; i++) {
      int frame = i;
      Pose pose = path == null || i == frames ? null : path.apply((double) i / (frames - 1));
      awaitWriters();
      if (act != null && i < frames) {
        act.accept(i);
      }
      context.runOnClient(
          mc -> {
            now[0] = frame;
            if (frame > 0) {
              grab(mc, dir.resolve("%04d.png".formatted(frame - 1)));
            }
            if (frame < frames) {
              if (pose != null) {
                place(mc, pose, frame);
              }
              if (operator != null) {
                outside = operator.at(mc, frame);
              }
              advance(mc);
            }
          });
      if (i < frames) {
        context.waitTick();
      }
      if (i % FPS == 0) {
        System.out.println("film " + shot + " frame " + i + "/" + frames);
      }
    }
    context.runOnClient(mc -> mc.getSoundManager().removeListener(ears));
    try {
      Files.write(dir.resolve("sounds.csv"), heard);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * A sound the game played, in earshot or not: its frame, file, volume, pitch and reach, and where it
   * was from the camera, which looks along z.
   */
  private static String hear(int frame, SoundInstance sound, float range) {
    Vec3 at = new Vec3(sound.getX(), sound.getY(), sound.getZ());
    if (!sound.isRelative()) {
      Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
      at = at.subtract(camera.position()).yRot((float) Math.toRadians(camera.yRot()));
    }
    return String.format(
         Locale.ROOT,
         "%d,%s,%.3f,%.3f,%.1f,%.2f,%.2f,%.2f",
         frame,
         sound.getSound().getLocation(),
         sound.getVolume(),
         sound.getPitch(),
         range,
         at.x,
         at.y,
         at.z);
  }

  /** Puts the camera at a pose, with nothing left to carry it between ticks. */
  private static void place(Minecraft mc, Pose pose, int frame) {
    double dx = pose.atX - pose.x;
    double dy = pose.atY - pose.y;
    double dz = pose.atZ - pose.z;
    float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
    float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    mc.player.snapTo(pose.x, pose.y - Captures.EYE_HEIGHT, pose.z, yaw, pitch);
    mc.player.setDeltaMovement(0, 0, 0);
    mc.player.setOldPosAndRot();
    BlockState at = mc.level.getBlockState(BlockPos.containing(pose.x, pose.y, pose.z));
    if (frame >= 0 && !at.isAir()) {
      System.out.println("film frame " + frame + ": the camera is inside " + at);
    }
  }

  /**
   * Moves the shader's clock one frame on and draws the coming frame at the end of its tick, so a
   * frame shows the world as it is at its tick however long the machine took to draw it.
   */
  private static void advance(Minecraft mc) {
    shaderClock += FRAME_NANOS;
    if (calm) {
      mc.level.setRainLevel(0);
      mc.level.setThunderLevel(0);
    }
    mc.getToastManager().clear();
    try {
      RESIDUAL.setFloat(mc.getDeltaTracker(), 1f);
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Saves the frame drawn last, writing it off the render thread. */
  private void grab(Minecraft mc, Path file) {
    backlog.incrementAndGet();
    Screenshot.takeScreenshot(
        mc.getMainRenderTarget(),
        image ->
            writers.execute(
                () -> {
                  try (image) {
                    image.writeToFile(file);
                  } catch (IOException | RuntimeException e) {
                    failure.compareAndSet(null, e);
                  } finally {
                    backlog.decrementAndGet();
                  }
                }));
  }

  /** Lets the writers catch up, so frames waiting to be written do not fill the memory. */
  private void awaitWriters() {
    long deadline = System.nanoTime() + 120_000_000_000L;
    while (backlog.get() > BACKLOG) {
      if (System.nanoTime() > deadline) {
        throw new IllegalStateException("frames are not being written");
      }
      try {
        Thread.sleep(5);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
    }
  }

  private static Field residual() {
    try {
      Field field = DeltaTracker.Timer.class.getDeclaredField("deltaTickResidual");
      field.setAccessible(true);
      return field;
    } catch (NoSuchFieldException e) {
      throw new IllegalStateException(e);
    }
  }
}
