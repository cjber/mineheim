package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Tier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Places a real altar in the test world for a test to use. */
public final class AltarSite {
  public record Site(BlockPos stone, BoundingBox box) {}

  private AltarSite() {}

  public static Site place(GameTestHelper helper, Tier tier, ChunkPos chunk) {
    ServerLevel level = helper.getLevel();
    Holder.Reference<Structure> altar =
        level
            .registryAccess()
            .lookupOrThrow(Registries.STRUCTURE)
            .getOrThrow(Altars.structure(tier));
    StructureStart start = start(level, altar, chunk, true);
    helper.assertTrue(start.isValid(), tier + " has an altar on flat land");
    // The piece's own box: the start's is wider, to shape the land round it.
    BoundingBox box = start.getPieces().getFirst().getBoundingBox();
    ChunkPos.rangeClosed(
            ChunkPos.containing(new BlockPos(box.minX() - 2, 0, box.minZ() - 2)),
            ChunkPos.containing(new BlockPos(box.maxX() + 2, 0, box.maxZ() + 2)))
        .forEach(part -> {
          level.getChunk(part.x(), part.z());
          start.placeInChunk(
              level,
              level.structureManager(),
              level.getChunkSource().getGenerator(),
              level.getRandom(),
              new BoundingBox(
                  part.getMinBlockX(),
                  level.getMinY(),
                  part.getMinBlockZ(),
                  part.getMaxBlockX(),
                  level.getMaxY(),
                  part.getMaxBlockZ()),
              part);
        });
    List<BlockPos> stones =
        BlockPos.betweenClosedStream(box)
            .filter(pos -> level.getBlockState(pos).is(Journey.OFFERING_STONE))
            .map(BlockPos::immutable)
            .toList();
    helper.assertValueEqual(stones.size(), 1, tier + " offering stones");
    BlockPos stone = stones.getFirst();
    BlockState state = level.getBlockState(stone);
    helper.assertValueEqual(state.getValue(OfferingStone.TIER), tier, "the tier of the stone");
    return new Site(stone, box);
  }

  /** The helper's coordinates for an absolute position, for layouts the helper has rotated. */
  public static BlockPos relative(GameTestHelper helper, BlockPos absolute) {
    BlockPos origin = helper.absolutePos(BlockPos.ZERO);
    BlockPos xAxis = helper.absolutePos(new BlockPos(1, 0, 0)).subtract(origin);
    BlockPos zAxis = helper.absolutePos(new BlockPos(0, 0, 1)).subtract(origin);
    int dx = absolute.getX() - origin.getX();
    int dz = absolute.getZ() - origin.getZ();
    return new BlockPos(
        dx * xAxis.getX() + dz * xAxis.getZ(),
        absolute.getY() - origin.getY(),
        dx * zAxis.getX() + dz * zAxis.getZ());
  }

  public static StructureStart start(
      ServerLevel level, Holder<Structure> altar, ChunkPos chunk, boolean anywhere) {
    var generator = level.getChunkSource().getGenerator();
    return altar
        .value()
        .generate(
            altar,
            level.dimension(),
            level.registryAccess(),
            generator,
            generator.getBiomeSource(),
            level.getChunkSource().randomState(),
            level.getStructureManager(),
            level.getSeed(),
            chunk,
            0,
            level,
            biome -> anywhere || altar.value().biomes().contains(biome));
  }
}
