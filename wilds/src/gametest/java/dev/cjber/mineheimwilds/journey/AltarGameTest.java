package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.Vec3;

/**
 * The altars themselves, and the carved rune that leads to the next one. The test world is flat.
 */
public final class AltarGameTest {
  private static final BlockPos FEET = new BlockPos(2, 1, 2);

  /** The most ticks a search may take. It runs beside the server, whose ticks here are short. */
  private static final int SEARCH = 6000;

  /** How far round a chunk, in chunks, the game may start to make the land with it. */
  private static final int MADE_TOO = 16;

  @GameTest(maxTicks = 400)
  public void everyAltarHasItsStoneInReach(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    for (Tier tier : Tier.values()) {
      ChunkPos chunk = new ChunkPos(300 + 20 * tier.ordinal(), 300);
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
      BlockState stone = level.getBlockState(stones.getFirst());
      helper.assertValueEqual(stone.getValue(OfferingStone.TIER), tier, "the tier of the stone");
      helper.assertTrue(reachable(level, box, stones.getFirst()), tier + "'s stone can be reached");
    }
    helper.succeed();
  }

  /** Whether someone walking in from outside, a step up at a time, can stand beside the stone. */
  private static boolean reachable(ServerLevel level, BoundingBox box, BlockPos stone) {
    BlockPos outside = new BlockPos(box.minX() - 1, box.minY(), box.minZ() - 1);
    BoundingBox around = box.inflatedBy(2);
    Deque<BlockPos> next = new ArrayDeque<>(List.of(outside));
    Set<BlockPos> seen = new HashSet<>(next);
    while (!next.isEmpty()) {
      BlockPos at = next.remove();
      if (at.distManhattan(stone) <= 2) {
        return true;
      }
      for (Direction direction : Direction.Plane.HORIZONTAL) {
        for (int up = -1; up <= 1; up++) {
          BlockPos to = at.relative(direction).above(up);
          if (around.isInside(to)
              && free(level, to)
              && free(level, to.above())
              && !free(level, to.below())
              && (up < 1 || free(level, at.above(2)))
              && seen.add(to)) {
            next.add(to);
          }
        }
      }
    }
    return false;
  }

  private static boolean free(ServerLevel level, BlockPos pos) {
    return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
  }

  @GameTest
  public void theRuneSeeksTheLowestTierStillStanding(GameTestHelper helper) {
    Progress progress = Progress.TYPE.constructor().get();
    progress.markDefeated(Tier.SWAMP);
    for (Tier tier : List.of(Tier.MEADOWS, Tier.BLACK_FOREST, Tier.MOUNTAINS, Tier.PLAINS)) {
      helper.assertValueEqual(AltarSearch.next(progress), Optional.of(tier), "the next tier");
      progress.markDefeated(tier);
    }
    helper.assertTrue(AltarSearch.next(progress).isEmpty(), "none are left");
    helper.succeed();
  }

  @GameTest(maxTicks = SEARCH)
  public void theRuneFindsTheNearestAltarWithoutLoadingLand(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    // Far from the land the tests stand on, which was made without structures.
    BlockPos from = helper.absolutePos(FEET).offset(20_000, 0, 20_000);
    int loaded = level.getChunkSource().getLoadedChunksCount();
    CompletableFuture<Optional<BlockPos>> search = new AltarSearch(level, Tier.MEADOWS, from).run();
    helper.assertValueEqual(
        level.getChunkSource().getLoadedChunksCount(), loaded, "chunks loaded by the search");
    CompletableFuture<Optional<BlockPos>> elsewhere =
        new AltarSearch(level, Tier.SWAMP, from).run();
    helper.succeedWhen(() -> {
      helper.assertTrue(search.isDone() && elsewhere.isDone(), "still searching");
      helper.assertTrue(elsewhere.join().isEmpty(), "there is no swamp in this world");
      double nearest =
          altarsAround(level, Tier.MEADOWS, from).stream()
              .mapToDouble(altar -> distance(altar, from))
              .min()
              .orElseThrow();
      helper.assertValueEqual(distance(search.join().orElseThrow(), from), nearest, "distance");
    });
  }

  private static List<BlockPos> altarsAround(ServerLevel level, Tier tier, BlockPos from) {
    var registries = level.registryAccess();
    Holder.Reference<Structure> altar =
        registries.lookupOrThrow(Registries.STRUCTURE).getOrThrow(Altars.structure(tier));
    var placement =
        (RandomSpreadStructurePlacement)
            registries
                .lookupOrThrow(Registries.STRUCTURE_SET)
                .getValueOrThrow(Altars.structureSet(tier))
                .placement();
    ChunkPos middle = ChunkPos.containing(from);
    List<BlockPos> altars = new ArrayList<>();
    for (int x = -3; x <= 3; x++) {
      for (int z = -3; z <= 3; z++) {
        ChunkPos chunk =
            placement.getPotentialStructureChunk(
                level.getSeed(),
                middle.x() + x * placement.spacing(),
                middle.z() + z * placement.spacing());
        StructureStart start = start(level, altar, chunk, false);
        if (start.isValid()
            && placement.isStructureChunk(
                level.getChunkSource().getGeneratorState(), chunk.x(), chunk.z())) {
          altars.add(start.getBoundingBox().getCenter());
        }
      }
    }
    return altars;
  }

  private static double distance(BlockPos one, BlockPos other) {
    return Math.hypot(one.getX() - other.getX(), one.getZ() - other.getZ());
  }

  private static StructureStart start(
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

  @GameTest(maxTicks = SEARCH)
  public void theRuneFliesTowardsTheAltarAndIsUsedUp(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    ItemStack runes = new ItemStack(Journey.CARVED_RUNE, 2);
    player.setItemInHand(InteractionHand.MAIN_HAND, runes);
    player.gameMode.useItem(player, helper.getLevel(), runes, InteractionHand.MAIN_HAND);
    CarvedRune.seek(helper.getLevel(), player, InteractionHand.MAIN_HAND, Tier.MEADOWS);
    helper.assertValueEqual(player.told(), "rune.mineheim_wilds.searching", "a second throw");
    CompletableFuture<Optional<BlockPos>> search =
        new AltarSearch(helper.getLevel(), Tier.MEADOWS, player.blockPosition()).run();
    helper.succeedWhen(() -> {
      helper.assertTrue(search.isDone(), "still searching");
      BlockPos altar = search.join().orElseThrow();
      EyeOfEnder rune = helper.findOneEntity(EntityType.EYE_OF_ENDER);
      Vec3 way = Vec3.atCenterOf(altar).subtract(player.position()).horizontal().normalize();
      Vec3 flown = rune.position().subtract(player.position()).horizontal();
      helper.assertTrue(flown.length() > 1, "still at the thrower");
      helper.assertTrue(flown.normalize().dot(way) > 0.95, "it flies towards the altar");
      helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "runes left");
      rune.discard();
      player.leave();
    });
  }

  @GameTest(maxTicks = SEARCH)
  public void theSearchPassesOverLandMadeWithoutAltars(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos from = helper.absolutePos(FEET).offset(-20_000, 0, -20_000);
    AltarSearch search = new AltarSearch(level, Tier.MEADOWS, from);
    List<AltarSearch.Altar> altars =
        Stream.generate(search::next).limit(30).map(Optional::orElseThrow).toList();
    helper.assertValueEqual(
        altars,
        altars.stream()
            .distinct()
            .sorted(Comparator.comparingDouble(altar -> distance(altar.pos(), from)))
            .toList(),
        "altars in order");
    // The test world makes land without structures.
    ChunkPos made = altars.getFirst().start();
    level.getChunk(made.x(), made.z());
    CompletableFuture<Optional<BlockPos>> found = new AltarSearch(level, Tier.MEADOWS, from).run();
    helper.succeedWhen(() -> {
      helper.assertTrue(found.isDone(), "still searching");
      BlockPos altar = found.join().orElseThrow();
      List<AltarSearch.Altar> passed =
          altars.stream().takeWhile(nearer -> !nearer.pos().equals(altar)).toList();
      helper.assertFalse(passed.isEmpty(), "the nearest altar was passed over");
      helper.assertTrue(
          passed.stream()
              .allMatch(nearer -> nearer.start().getChessboardDistance(made) <= MADE_TOO),
          "only made land was passed over");
    });
  }

  @GameTest(maxTicks = SEARCH)
  public void theRuneIsKeptWhenThereIsNoAltar(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    ItemStack runes = new ItemStack(Journey.CARVED_RUNE, 2);
    player.setItemInHand(InteractionHand.MAIN_HAND, runes);
    CarvedRune.seek(helper.getLevel(), player, InteractionHand.MAIN_HAND, Tier.SWAMP);
    helper.succeedWhen(() -> {
      helper.assertValueEqual(player.told(), "rune.mineheim_wilds.nothing_near", "first throw");
      CarvedRune.seek(helper.getLevel(), player, InteractionHand.MAIN_HAND, Tier.SWAMP);
      helper.assertValueEqual(
          player.told(), "rune.mineheim_wilds.nothing_near", "answered without a new search");
      helper.assertValueEqual(runes.getCount(), 2, "runes left");
      player.leave();
    });
  }

  @GameTest(maxTicks = SEARCH)
  public void aRunePutAwayDoesNotFly(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    ItemStack rune = new ItemStack(Journey.CARVED_RUNE);
    player.setItemInHand(InteractionHand.MAIN_HAND, rune);
    CarvedRune.seek(helper.getLevel(), player, InteractionHand.MAIN_HAND, Tier.MEADOWS);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    helper.succeedWhen(() -> {
      helper.assertValueEqual(player.told(), "rune.mineheim_wilds.not_in_hand", "the action bar");
      helper.assertValueEqual(rune.getCount(), 1, "runes left");
      player.leave();
    });
  }

  @GameTest
  public void recipesUnlockAsTheyMatter(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    player.tick();
    knows(helper, player, "carved_rune", true);
    List<ItemStack> finds =
        List.of(
            new ItemStack(Boss.SKOVHORN.spoil()),
            new ItemStack(Items.COPPER_INGOT),
            new ItemStack(Boss.ROTVID.spoil()),
            new ItemStack(Boss.MOSEKONG.spoil()),
            new ItemStack(Boss.ISGRIM.spoil()));
    List<String> recipes =
        List.of(
            "antler_pickaxe",
            "smithing_table_from_copper",
            "rooted_pickaxe",
            "bog_iron_pickaxe",
            "frost_pickaxe");
    for (int i = 0; i < finds.size(); i++) {
      knows(helper, player, recipes.get(i), false);
      player.getInventory().add(finds.get(i));
      player.tick();
      knows(helper, player, recipes.get(i), true);
    }
    player.leave();
    helper.succeed();
  }

  private static void knows(
      GameTestHelper helper, TestPlayer player, String recipe, boolean known) {
    helper.assertValueEqual(
        player
            .getRecipeBook()
            .contains(ResourceKey.create(Registries.RECIPE, MineheimWilds.id(recipe))),
        known,
        "whether the recipe book has " + recipe);
  }
}
