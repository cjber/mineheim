package dev.cjber.mineheimislands.mixin;

import dev.cjber.mineheimislands.IslandSpawn;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Picks the initial spawn from the island world's own rules instead of the vanilla climate target:
 * the nearest Meadows land whose surrounding land is all Meadows tier.
 */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
  @Inject(method = "setInitialSpawn", at = @At("HEAD"), cancellable = true)
  private static void mineheim_islands$setInitialSpawn(
      ServerLevel level,
      ServerLevelData levelData,
      boolean spawnBonusChest,
      boolean isDebug,
      LevelLoadListener levelLoadListener,
      CallbackInfo info) {
    if ((SharedConstants.DEBUG_ONLY_GENERATE_HALF_THE_WORLD && SharedConstants.DEBUG_WORLD_RECREATE)
        || isDebug) {
      return;
    }
    if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)
        || !generator.stable(NoiseGeneratorSettings.OVERWORLD)) {
      return;
    }
    BlockPos found = IslandSpawn.find(level, generator);
    if (found == null) {
      return;
    }

    ServerChunkCache chunkSource = level.getChunkSource();
    ChunkPos spawnChunk = ChunkPos.containing(found);
    levelLoadListener.start(LevelLoadListener.Stage.PREPARE_GLOBAL_SPAWN, 0);
    levelLoadListener.updateFocus(level.dimension(), spawnChunk);
    int height = chunkSource.getGenerator().getSpawnHeight(level);
    if (height < level.getMinY()) {
      BlockPos worldPosition = spawnChunk.getWorldPosition();
      height =
          level.getHeight(
              Heightmap.Types.WORLD_SURFACE, worldPosition.getX() + 8, worldPosition.getZ() + 8);
    }
    levelData.setSpawn(
        RespawnData.of(
            level.dimension(), spawnChunk.getWorldPosition().offset(8, height, 8), 0.0F, 0.0F));
    int xChunkOffset = 0;
    int zChunkOffset = 0;
    int dXChunk = 0;
    int dZChunk = -1;
    for (int i = 0; i < Mth.square(11); i++) {
      if (xChunkOffset >= -5 && xChunkOffset <= 5 && zChunkOffset >= -5 && zChunkOffset <= 5) {
        BlockPos testedPos =
            PlayerSpawnFinder.getSpawnPosInChunk(
                level, new ChunkPos(spawnChunk.x() + xChunkOffset, spawnChunk.z() + zChunkOffset));
        if (testedPos != null) {
          levelData.setSpawn(RespawnData.of(level.dimension(), testedPos, 0.0F, 0.0F));
          break;
        }
      }
      if (xChunkOffset == zChunkOffset
          || xChunkOffset < 0 && xChunkOffset == -zChunkOffset
          || xChunkOffset > 0 && xChunkOffset == 1 - zChunkOffset) {
        int olddx = dXChunk;
        dXChunk = -dZChunk;
        dZChunk = olddx;
      }
      xChunkOffset += dXChunk;
      zChunkOffset += dZChunk;
    }
    if (spawnBonusChest) {
      level
          .registryAccess()
          .lookup(Registries.CONFIGURED_FEATURE)
          .flatMap(registry ->
              registry.get(net.minecraft.data.worldgen.features.MiscOverworldFeatures.BONUS_CHEST))
          .ifPresent(feature ->
              ((net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>) feature.value())
                  .place(
                      level,
                      chunkSource.getGenerator(),
                      level.getRandom(),
                      levelData.getRespawnData().pos()));
    }
    levelLoadListener.finish(LevelLoadListener.Stage.PREPARE_GLOBAL_SPAWN);
    info.cancel();
  }
}
