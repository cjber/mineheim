package dev.cjber.mineheimwilds.sea.client;

import dev.cjber.mineheimwilds.sea.Sea;
import dev.cjber.mineheimwilds.sea.SeaItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What a storm at sea looks and sounds like to the player in it. */
public final class SeaClient {
  private static final float FOG_START = 2;
  private static final float FOG_END = 56;
  private static final float DARKEN = 0.35f;
  private static final float EASE = 0.02f;
  private static final int SPRAY = 14;
  private static final int BELOW_DECK = 6;

  private static float storm;
  private static float oldStorm;
  private static @Nullable SeaWindSound sound;

  private SeaClient() {}

  public static void register() {
    ModelLayerRegistry.registerModelLayer(SerpentModels.HEAD, SerpentModels::head);
    ModelLayerRegistry.registerModelLayer(SerpentModels.LARGE, () -> SerpentModels.body(0));
    ModelLayerRegistry.registerModelLayer(SerpentModels.MEDIUM, () -> SerpentModels.body(1));
    ModelLayerRegistry.registerModelLayer(SerpentModels.SMALL, () -> SerpentModels.body(2));
    ModelLayerRegistry.registerModelLayer(SerpentModels.TAIL, SerpentModels::tail);
    EntityRenderers.register(SeaItems.SERPENT, SerpentRenderer::new);
    ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> Sea.track(entity, level));
    ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> Sea.untrack(entity, level));
    ClientTickEvents.END_LEVEL_TICK.register(SeaClient::tick);
    ClientPlayConnectionEvents.DISCONNECT.register(
        (listener, client) -> client.execute(SeaClient::calm));
  }

  /** The next world starts without the storm of the last. */
  private static void calm() {
    storm = 0;
    oldStorm = 0;
    if (sound != null) {
      Minecraft.getInstance().getSoundManager().stop(sound);
      sound = null;
    }
  }

  private static void tick(ClientLevel level) {
    Minecraft client = Minecraft.getInstance();
    if (client.player == null) {
      return;
    }
    BlockPos pos = client.player.blockPosition();
    float now = pos.getY() < level.getSeaLevel() - BELOW_DECK ? 0 : Sea.storm(level, pos);
    oldStorm = storm;
    storm = Mth.approach(storm, now, EASE);
    if (storm <= 0) {
      return;
    }
    if (sound == null || !client.getSoundManager().isActive(sound)) {
      sound = new SeaWindSound(client.player);
      client.getSoundManager().play(sound);
    }
    spray(level, client.gameRenderer.getMainCamera().position());
    RandomSource random = level.getRandom();
    if (random.nextInt(70) == 0) {
      level.playLocalSound(
          client.player.getX() + random.nextGaussian() * 8,
          client.player.getY() - 1,
          client.player.getZ() + random.nextGaussian() * 8,
          SoundEvents.GENERIC_SPLASH,
          SoundSource.WEATHER,
          0.5f * storm,
          0.45f + random.nextFloat() * 0.15f,
          false);
    }
  }

  public static float storm() {
    return storm;
  }

  /** Flecks of foam torn off the water, blown the way the wind shoves the boat. */
  private static void spray(ClientLevel level, Vec3 eye) {
    Double surface = Sea.surface(level, eye);
    if (surface == null) {
      return;
    }
    RandomSource random = level.getRandom();
    Vec3 wind = Sea.windDirection(level.getGameTime()).scale(0.35 + 0.35 * storm);
    for (int i = 0; i < SPRAY * storm; i++) {
      double x = eye.x - wind.x * 10 + random.nextGaussian() * 11;
      double z = eye.z - wind.z * 10 + random.nextGaussian() * 11;
      if (level.getFluidState(BlockPos.containing(x, surface, z)).isEmpty()) {
        continue;
      }
      double y = surface + 0.15 + random.nextDouble() * 0.5;
      level.addParticle(
          i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH,
          x,
          y,
          z,
          wind.x,
          0.03 + random.nextDouble() * 0.08,
          wind.z);
    }
  }

  /** How far one can see through a storm. Eased by ratio, so that rain alone closes the view. */
  public static float view(float distance, float strength) {
    return distance <= FOG_END
        ? distance
        : distance * (float) Math.pow(FOG_END / distance, strength);
  }

  /** Draws the fog in and darkens it, by as much as it storms. */
  public static void thicken(FogData fog, float renderDistance, float partialTicks) {
    float strength = Mth.lerp(partialTicks, oldStorm, storm);
    if (strength <= 0 || renderDistance <= FOG_END) {
      return;
    }
    float end = view(renderDistance, strength);
    fog.environmentalStart = Mth.lerp(strength, Math.min(fog.environmentalStart, end), FOG_START);
    fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
    fog.skyEnd = Math.min(fog.skyEnd, end);
    fog.cloudEnd = Math.min(fog.cloudEnd, end);
    float shade = 1 - DARKEN * strength;
    fog.color.mul(shade, shade, shade, 1);
  }
}
