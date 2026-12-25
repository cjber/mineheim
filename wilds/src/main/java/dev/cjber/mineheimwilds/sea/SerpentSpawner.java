package dev.cjber.mineheimwilds.sea;

import com.mojang.serialization.Codec;
import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Sends a serpent after a crew that sails deep water at night or in a thunderstorm. */
public final class SerpentSpawner {
  /** The game time until which no serpent comes for a player. */
  private static final AttachmentType<Long> LEFT_ALONE_UNTIL =
      AttachmentRegistry.create(
          MineheimWilds.id("serpent_left_alone_until"),
          builder -> builder.persistent(Codec.LONG).copyOnDeath());

  private static final int INTERVAL = 200;
  private static final int NIGHT_ONE_IN = 60;
  private static final int THUNDER_ONE_IN = 25;
  private static final int REST = 24000;
  private static final int CREW_RANGE = 64;
  private static final int DISTANCE = 32;

  private SerpentSpawner() {}

  static void tick(ServerLevel level) {
    if (level.getGameTime() % INTERVAL != 0
        || !hunts(level)
        || level.getDifficulty() == Difficulty.PEACEFUL) {
      return;
    }
    Set<Entity> vessels = new HashSet<>();
    for (ServerPlayer player : level.players()) {
      Entity vessel = quarry(player);
      if (vessel != null
          && vessels.add(vessel)
          && level.getRandom().nextInt(level.isThundering() ? THUNDER_ONE_IN : NIGHT_ONE_IN) == 0) {
        spawn(level, vessel);
      }
    }
  }

  static boolean hunts(ServerLevel level) {
    return level.isDarkOutside() || level.isThundering();
  }

  /** The vessel a serpent may come for because this player is aboard, if there is one. */
  public static @Nullable Entity quarry(ServerPlayer player) {
    ServerLevel level = player.level();
    if (!Serpent.isPrey(player)
        || player.getAttachedOrElse(LEFT_ALONE_UNTIL, 0L) > level.getGameTime()
        || !level.getBiome(player.blockPosition()).is(Sea.SERPENT_WATERS)) {
      return null;
    }
    Entity vessel = Sea.vessel(player);
    if (vessel == null) {
      return null;
    }
    Double surface = Sea.surface(level, vessel.position());
    return surface != null && Sea.isDeep(level, vessel.position(), surface) ? vessel : null;
  }

  /** Puts a serpent deep in the water out of reach of the vessel. */
  public static @Nullable Serpent spawn(ServerLevel level, Entity vessel) {
    RandomSource random = level.getRandom();
    for (int tries = 0; tries < 8; tries++) {
      double angle = random.nextDouble() * Math.PI * 2;
      Vec3 place = vessel.position().add(Math.cos(angle) * DISTANCE, 0, Math.sin(angle) * DISTANCE);
      Double surface = Sea.surface(level, place);
      if (surface == null || !Sea.isDeep(level, place, surface)) {
        continue;
      }
      Serpent serpent = SeaItems.SERPENT.create(level, EntitySpawnReason.EVENT);
      if (serpent == null) {
        return null;
      }
      float yaw = (float) Math.toDegrees(angle) + 90;
      serpent.snapTo(place.x, surface - Sea.DEEP, place.z, yaw, 0);
      level.addFreshEntity(serpent);
      level.playSound(
          null,
          place.x,
          surface,
          place.z,
          SoundEvents.ELDER_GUARDIAN_AMBIENT,
          SoundSource.HOSTILE,
          6,
          0.5f);
      for (ServerPlayer player : level.players()) {
        if (player.distanceToSqr(vessel) < CREW_RANGE * CREW_RANGE) {
          player.setAttached(LEFT_ALONE_UNTIL, level.getGameTime() + REST);
        }
      }
      return serpent;
    }
    return null;
  }
}
