package dev.cjber.mineheim.capture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.DoubleFunction;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Films the trailer, one shot per run (CAPTURE_FILM names it). The camera flies a path and a frame is
 * saved for every game tick, so a shot plays back smoothly at {@link #FPS} however slowly the machine
 * draws it. scripts/film.sh encodes the frames and cuts the shots together.
 */
@SuppressWarnings("UnstableApiUsage")
public final class Film {
  /**
   * The shader's clock in nanoseconds, or -1 for the real time. While filming it moves one frame of the
   * film per tick, so water and clouds move at the film's pace rather than the machine's. Read by
   * IrisTimerMixin.
   */
  public static volatile long shaderClock = -1;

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
  private final AtomicReference<IOException> failure = new AtomicReference<>();

  Film(Captures captures, ClientGameTestContext context) {
    this.captures = captures;
    this.context = context;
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

  void shoot(String shot) {
    captures.shaders(true);
    captures.run("gamemode spectator @a", "weather clear");
    context.runOnClient(
        mc -> {
          mc.options.hideGui = true;
          // Flying changes the field of view; every shot keeps the one it sets.
          mc.options.fovEffectScale().set(0.0);
        });
    context.getInput().resizeWindow(1920, 1080);
    switch (shot) {
      // Low over the fjord at sunset, toward the longhouse and the cog at its jetty.
      case "fjord" ->
          fly(shot, 12200, 50, 216,
              new Pose(4902, 75, -9508, 4857, 77, -9588),
              new Pose(4882, 67.5, -9537, 4855, 75.5, -9586));
      // Along the water past the cog, the longhouse up the bank behind it.
      case "jetty" ->
          fly(shot, 12200, 50, 192,
              new Pose(4840, 67, -9551, 4864, 69, -9572),
              new Pose(4853, 66.4, -9543, 4864, 69, -9572));
      // A dusk turn around the lit portal, across the side of the ring left open.
      case "stones" -> {
        BlockPos site = captures.ring();
        double cx = site.getX() + 0.5;
        double cy = site.getY() + 2.6;
        double cz = site.getZ() + 1;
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
      // Along the fermenters by the north wall, three batches ready and one still working.
      case "mead" -> {
        captures.fermenters();
        double eye = Homestead.FLOOR + 3.4;
        double z = Homestead.RIDGE - 0.9;
        double wall = Homestead.RIDGE - 4;
        fly(shot, 15000, 55, 192,
            new Pose(Homestead.HEARTH + 4.4, eye, z, Homestead.HEARTH + 2.2, Homestead.FLOOR + 1.6, wall),
            new Pose(Homestead.HEARTH - 1.8, eye, z, Homestead.HEARTH - 1.4, Homestead.FLOOR + 1.6, wall));
      }
      // Home through a snowstorm to the lit door, seen from behind.
      case "storm" -> {
        captures.snowstorm();
        prepare(null);
        context.getInput().holdKey(options -> options.keyUp);
        roll(shot, 96, null);
        context.getInput().releaseKey(options -> options.keyUp);
      }
      // Up and away from the jetty at sunset, over the homestead and its fjord.
      case "farewell" ->
          fly(shot, 12350, 50, 216,
              new Pose(4851, 65, -9555, 4858, 70, -9580),
              new Pose(4834, 92, -9530, 4857, 75, -9594));
      default -> throw new IllegalArgumentException("no shot named " + shot);
    }
    context.waitFor(mc -> backlog.get() == 0, 20 * 60 * 5);
    if (failure.get() != null) {
      throw new UncheckedIOException(failure.get());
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
    roll(shot, frames, path);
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
   * moves on its own) and the frame drawn for the tick before is saved.
   */
  private void roll(String shot, int frames, DoubleFunction<Pose> path) {
    Path dir = FabricLoader.getInstance().getGameDir().resolve("film/" + shot);
    try {
      Files.createDirectories(dir);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    for (int i = 0; i <= frames; i++) {
      int frame = i;
      Pose pose = path == null || i == frames ? null : path.apply((double) i / (frames - 1));
      awaitWriters();
      context.runOnClient(
          mc -> {
            if (frame > 0) {
              grab(mc, dir.resolve("%04d.png".formatted(frame - 1)));
            }
            if (frame < frames) {
              if (pose != null) {
                place(mc, pose, frame);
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
                  } catch (IOException e) {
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
