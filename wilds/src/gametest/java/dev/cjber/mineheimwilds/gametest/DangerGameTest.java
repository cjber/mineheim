package dev.cjber.mineheimwilds.gametest;

import dev.cjber.mineheimwilds.Danger;
import dev.cjber.mineheimwilds.Tier;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** What a player meets: tougher mobs, stars, and nothing changed that should not be. */
public final class DangerGameTest {
  private static final Vec3 SPOT = new Vec3(4.5, 1, 4.5);

  /** A mob ready to be added in the middle of the test. */
  private static <T extends Mob> T create(
      GameTestHelper helper, EntityType<T> type, EntitySpawnReason reason) {
    T mob = type.create(helper.getLevel(), reason);
    Vec3 pos = helper.absoluteVec(SPOT);
    mob.snapTo(pos.x, pos.y, pos.z, 0, 0);
    mob.setNoAi(true);
    return mob;
  }

  private static <T extends Mob> T spawn(
      GameTestHelper helper, EntityType<T> type, Tier tier, int stars) {
    T mob = create(helper, type, EntitySpawnReason.NATURAL);
    Danger.preset(mob, new Danger(tier, stars));
    helper.getLevel().addFreshEntity(mob);
    return mob;
  }

  private static <T extends Mob> T spawnUnmarked(
      GameTestHelper helper, EntityType<T> type, EntitySpawnReason reason) {
    T mob = create(helper, type, reason);
    helper.getLevel().addFreshEntity(mob);
    return mob;
  }

  private static CompoundTag save(Entity entity) {
    TagValueOutput output =
        TagValueOutput.createWithContext(
            ProblemReporter.DISCARDING, entity.level().registryAccess());
    entity.save(output);
    return output.buildResult();
  }

  private static LivingEntity load(ServerLevel level, CompoundTag tag, EntitySpawnReason reason) {
    return (LivingEntity) EntityType.loadEntityRecursive(tag, level, reason, EntityProcessor.NOP);
  }

  private static void assertClose(
      GameTestHelper helper, double actual, double expected, String what) {
    helper.assertTrue(
        Math.abs(actual - expected) < 0.01, what + ": expected " + expected + ", was " + actual);
  }

  private static void assertMark(
      GameTestHelper helper, Entity entity, Tier tier, int stars, String what) {
    helper.assertValueEqual(new Danger(tier, stars), Danger.of(entity), what);
  }

  @GameTest
  public void mobTakesTheTierOfItsBiome(GameTestHelper helper) {
    Map<ResourceKey<Biome>, Tier> biomes =
        Map.of(
            Biomes.FOREST, Tier.MEADOWS,
            Biomes.TAIGA, Tier.BLACK_FOREST,
            Biomes.SWAMP, Tier.SWAMP,
            Biomes.GROVE, Tier.MOUNTAINS,
            Biomes.DESERT, Tier.PLAINS);
    Map<Tier, Double> health =
        Map.of(
            Tier.MEADOWS, 20.0,
            Tier.BLACK_FOREST, 25.0,
            Tier.SWAMP, 30.0,
            Tier.MOUNTAINS, 35.0,
            Tier.PLAINS, 40.0);
    biomes.forEach((biome, tier) -> {
      Surface.set(helper, biome);
      // Mobs from a spawner have no stars, which would change their health.
      Mob mob = spawnUnmarked(helper, EntityType.SKELETON, EntitySpawnReason.SPAWNER);
      assertMark(helper, mob, tier, 0, "skeleton in " + biome.identifier());
      assertClose(helper, mob.getMaxHealth(), health.get(tier), "max health in " + tier);
      assertClose(helper, mob.getHealth(), health.get(tier), "health in " + tier);
      mob.discard();
    });
    helper.succeed();
  }

  @GameTest
  public void everyWayInMarksTheMob(GameTestHelper helper) {
    Surface.set(helper, Biomes.DESERT);
    for (EntitySpawnReason reason : EntitySpawnReason.values()) {
      Mob mob = spawnUnmarked(helper, EntityType.ZOMBIE, reason);
      helper.assertTrue(
          Danger.of(mob) != null && Danger.of(mob).tier() == Tier.PLAINS, "marked by " + reason);
      mob.discard();
    }
    helper.succeed();
  }

  @GameTest
  public void mobsPlacedByWorldGenerationAreMarked(GameTestHelper helper) {
    Surface.set(helper, Biomes.DESERT);
    ServerLevel level = helper.getLevel();
    CompoundTag tag = save(create(helper, EntityType.PILLAGER, EntitySpawnReason.STRUCTURE));
    LivingEntity mob = load(level, tag, EntitySpawnReason.LOAD);
    level.addWorldGenChunkEntities(Stream.of(mob));
    helper.assertTrue(
        Danger.of(mob) != null && Danger.of(mob).tier() == Tier.PLAINS, "an outpost guard");
    mob.discard();
    helper.succeed();
  }

  @GameTest
  public void starsMakeAMobTougherAndBigger(GameTestHelper helper) {
    Mob one = spawn(helper, EntityType.ZOMBIE, Tier.BLACK_FOREST, 1);
    Mob two = spawn(helper, EntityType.ZOMBIE, Tier.BLACK_FOREST, 2);
    assertClose(helper, one.getMaxHealth(), 20 * 1.25 * 2, "health with one star");
    assertClose(helper, two.getMaxHealth(), 20 * 1.25 * 3, "health with two stars");
    assertClose(helper, one.getScale(), 1.1, "size with one star");
    assertClose(helper, two.getScale(), 1.2, "size with two stars");
    one.discard();
    two.discard();
    helper.succeed();
  }

  @GameTest
  public void starredMobFitsUnderALowCeiling(GameTestHelper helper) {
    for (int x = 3; x <= 5; x++) {
      for (int z = 3; z <= 5; z++) {
        helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        helper.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
      }
    }
    Mob mob = spawn(helper, EntityType.ZOMBIE, Tier.SWAMP, 2);
    assertClose(helper, mob.getMaxHealth(), 20 * 1.5 * 3, "it still has the health of its stars");
    // A mob takes on a new size when it next ticks.
    helper.runAfterDelay(
        5,
        () -> {
          helper.assertTrue(helper.getLevel().noCollision(mob), "the zombie fits where it is");
          mob.discard();
          helper.succeed();
        });
  }

  @GameTest
  public void starsAreAsLikelyAsTheTierSays(GameTestHelper helper) {
    int rolls = 100_000;
    double[][] chances = {{0, 0}, {0.10, 0.02}, {0.15, 0.04}, {0.20, 0.06}, {0.25, 0.08}};
    RandomSource random = RandomSource.create(1);
    for (Tier tier : Tier.values()) {
      int[] counts = new int[3];
      for (int i = 0; i < rolls; i++) {
        counts[Danger.roll(tier, random).stars()]++;
      }
      assertClose(
          helper, counts[1] / (double) rolls, chances[tier.ordinal()][0], tier + " one star");
      assertClose(
          helper, counts[2] / (double) rolls, chances[tier.ordinal()][1], tier + " two stars");
    }
    helper.succeed();
  }

  @GameTest
  public void spawnerNeverMakesStars(GameTestHelper helper) {
    Surface.set(helper, Biomes.DESERT);
    CompoundTag config = new CompoundTag();
    config.putString("id", "minecraft:spider");
    int naturalStars = 0;
    for (int i = 0; i < 200; i++) {
      Mob trial = spawnUnmarked(helper, EntityType.ZOMBIE, EntitySpawnReason.TRIAL_SPAWNER);
      helper.assertValueEqual(0, Danger.of(trial).stars(), "stars from a trial spawner");
      trial.discard();

      LivingEntity spider = load(helper.getLevel(), config, EntitySpawnReason.SPAWNER);
      spider.setPos(helper.absoluteVec(SPOT));
      Mob rider = create(helper, EntityType.SKELETON, EntitySpawnReason.JOCKEY);
      rider.startRiding(spider, true, false);
      helper.getLevel().addFreshEntityWithPassengers(spider);
      helper.assertValueEqual(0, Danger.of(spider).stars(), "stars from a spawner");
      helper.assertValueEqual(0, Danger.of(rider).stars(), "stars of a rider from a spawner");
      rider.discard();
      spider.discard();

      Mob natural = spawnUnmarked(helper, EntityType.ZOMBIE, EntitySpawnReason.NATURAL);
      naturalStars += Danger.of(natural).stars();
      natural.discard();
    }
    helper.assertTrue(naturalStars > 0, "the same place gives stars to natural spawns");
    helper.succeed();
  }

  /** The Nether has no tiers, so its spawners leave no mark that would tell their mobs apart. */
  @GameTest
  public void mobsThroughAPortalOrCalledForHelpHaveNoStars(GameTestHelper helper) {
    Surface.set(helper, Biomes.DESERT);
    ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
    nether.getChunk(0, 0);
    for (int i = 0; i < 50; i++) {
      Mob blaze = EntityType.BLAZE.create(nether, EntitySpawnReason.SPAWNER);
      blaze.snapTo(8, 100, 8, 0, 0);
      nether.addFreshEntity(blaze);
      Entity arrived =
          blaze.teleport(
              new TeleportTransition(
                  helper.getLevel(),
                  helper.absoluteVec(SPOT),
                  Vec3.ZERO,
                  0,
                  0,
                  TeleportTransition.DO_NOTHING));
      assertMark(helper, arrived, Tier.PLAINS, 0, "a blaze from the Nether");
      arrived.discard();

      Mob called = spawnUnmarked(helper, EntityType.ZOMBIE, EntitySpawnReason.REINFORCEMENT);
      assertMark(helper, called, Tier.PLAINS, 0, "a zombie called for help");
      called.discard();
    }
    helper.succeed();
  }

  @GameTest
  public void bossesAndPeacefulMobsAreUntouched(GameTestHelper helper) {
    Surface.set(helper, Biomes.DESERT);
    for (EntityType<? extends Mob> type :
        List.of(
            EntityType.WITHER,
            EntityType.WARDEN,
            EntityType.COW,
            EntityType.WOLF,
            EntityType.IRON_GOLEM,
            EntityType.VILLAGER)) {
      Mob mob = create(helper, type, EntitySpawnReason.NATURAL);
      double health = mob.getMaxHealth();
      helper.getLevel().addFreshEntity(mob);
      helper.assertTrue(Danger.of(mob) == null, type + " has no danger");
      assertClose(helper, mob.getMaxHealth(), health, type + " health");
      mob.discard();
    }
    helper.succeed();
  }

  @GameTest
  public void netherMobsAreUntouchedAtHome(GameTestHelper helper) {
    ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
    nether.getChunk(0, 0);
    Mob mob = EntityType.BLAZE.create(nether, EntitySpawnReason.NATURAL);
    mob.snapTo(8, 100, 8, 0, 0);
    nether.addFreshEntity(mob);
    helper.assertTrue(Danger.of(mob) == null, "a blaze in the Nether has no danger");
    mob.discard();
    helper.succeed();
  }

  @GameTest
  public void savedMobIsNotStrengthenedAgain(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    Mob mob = spawn(helper, EntityType.ZOMBIE, Tier.PLAINS, 2);
    assertClose(helper, mob.getMaxHealth(), 120, "health before saving");
    mob.setHealth(90);
    CompoundTag tag = save(mob);
    mob.discard();
    LivingEntity loaded = load(level, tag, EntitySpawnReason.LOAD);
    level.addFreshEntity(loaded);
    assertMark(helper, loaded, Tier.PLAINS, 2, "danger after loading");
    assertClose(helper, loaded.getMaxHealth(), 120, "max health after loading");
    assertClose(helper, loaded.getHealth(), 90, "health after loading");
    assertClose(helper, loaded.getScale(), 1.2, "size after loading");
    loaded.discard();
    helper.succeed();
  }

  @GameTest
  public void drownedZombieKeepsItsStars(GameTestHelper helper) {
    Mob zombie = spawn(helper, EntityType.ZOMBIE, Tier.SWAMP, 1);
    Mob drowned =
        zombie.convertTo(
            EntityType.DROWNED, ConversionParams.single(zombie, true, true), mob -> {});
    assertMark(helper, drowned, Tier.SWAMP, 1, "danger of the drowned");
    assertClose(helper, drowned.getMaxHealth(), 60, "health of the drowned");
    assertClose(helper, drowned.getScale(), 1.1, "size of the drowned");
    drowned.discard();
    helper.succeed();
  }

  @GameTest
  public void curedVillagerIsNoLongerDangerous(GameTestHelper helper) {
    Mob zombie = spawn(helper, EntityType.ZOMBIE_VILLAGER, Tier.PLAINS, 2);
    Mob villager =
        zombie.convertTo(
            EntityType.VILLAGER, ConversionParams.single(zombie, false, false), mob -> {});
    helper.assertTrue(Danger.of(villager) == null, "a villager has no danger");
    assertClose(helper, villager.getMaxHealth(), 20, "health of the villager");
    assertClose(helper, villager.getScale(), 1, "size of the villager");
    villager.discard();
    helper.succeed();
  }

  @GameTest
  public void slimeSplitsIntoSlimesOfItsKind(GameTestHelper helper) {
    Slime slime = create(helper, EntityType.SLIME, EntitySpawnReason.NATURAL);
    slime.setSize(4, true);
    Danger.preset(slime, new Danger(Tier.SWAMP, 1));
    helper.getLevel().addFreshEntity(slime);
    assertClose(helper, slime.getMaxHealth(), 48, "health of the slime");
    slime.setHealth(0);
    slime.remove(Entity.RemovalReason.KILLED);
    List<Slime> parts = helper.getEntities(EntityType.SLIME);
    helper.assertTrue(parts.size() >= 2, "the slime split");
    for (Slime part : parts) {
      assertMark(helper, part, Tier.SWAMP, 1, "danger of a part");
      assertClose(helper, part.getMaxHealth(), 12, "health of a part");
      part.discard();
    }
    helper.succeed();
  }

  /** The health an iron golem loses to a hit. */
  private static float hit(GameTestHelper helper, Consumer<Mob> hit) {
    Mob golem = create(helper, EntityType.IRON_GOLEM, EntitySpawnReason.NATURAL);
    golem.setPos(golem.position().add(2, 0, 0));
    helper.getLevel().addFreshEntity(golem);
    hit.accept(golem);
    float lost = golem.getMaxHealth() - golem.getHealth();
    golem.discard();
    return lost;
  }

  @GameTest
  public void dangerousMobsHitHarderInEveryWay(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    Mob zombie = spawn(helper, EntityType.ZOMBIE, Tier.BLACK_FOREST, 0);
    assertClose(
        helper, hit(helper, golem -> zombie.doHurtTarget(level, golem)), 3 * 1.15, "a punch");
    zombie.discard();

    Mob skeleton = spawn(helper, EntityType.SKELETON, Tier.BLACK_FOREST, 1);
    Arrow arrow = new Arrow(level, skeleton, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
    DamageSource shot = level.damageSources().arrow(arrow, arrow.getOwner());
    assertClose(
        helper, hit(helper, golem -> golem.hurtServer(level, shot, 4)), 4 * 1.15 * 1.5, "an arrow");
    DamageSource thorns = level.damageSources().thorns(skeleton);
    assertClose(helper, hit(helper, golem -> golem.hurtServer(level, thorns, 4)), 4, "thorns");
    skeleton.discard();

    float[] blasts = new float[2];
    for (int i = 0; i < 2; i++) {
      Mob creeper = spawn(helper, EntityType.CREEPER, i == 0 ? Tier.MEADOWS : Tier.PLAINS, i * 2);
      blasts[i] =
          hit(
              helper,
              golem ->
                  level.explode(
                      creeper,
                      creeper.getX(),
                      creeper.getY(),
                      creeper.getZ(),
                      2,
                      Level.ExplosionInteraction.NONE));
      creeper.discard();
    }
    helper.assertTrue(blasts[0] > 1, "the blast reaches the golem");
    assertClose(helper, blasts[1] / blasts[0], 1.6 * 2, "a two star creeper's blast");
    helper.succeed();
  }

  @GameTest
  public void difficultyAppliesOnTop(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    MinecraftServer server = level.getServer();
    Difficulty before = level.getDifficulty();
    Mob zombie = spawn(helper, EntityType.ZOMBIE, Tier.PLAINS, 0);
    Map<Difficulty, Double> expected =
        Map.of(
            Difficulty.PEACEFUL,
            0.0,
            Difficulty.EASY,
            4 * 1.6 / 2 + 1,
            Difficulty.NORMAL,
            4 * 1.6,
            Difficulty.HARD,
            4 * 1.6 * 1.5);
    expected.forEach((difficulty, damage) -> {
      server.setDifficulty(difficulty, true);
      Player player = helper.makeMockPlayer(GameType.SURVIVAL);
      player.hurtServer(level, level.damageSources().mobAttack(zombie), 4);
      assertClose(
          helper, player.getMaxHealth() - player.getHealth(), damage, "a hit on " + difficulty);
    });
    server.setDifficulty(before, true);
    zombie.discard();
    helper.succeed();
  }

  @GameTest
  public void starsMultiplyDrops(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    for (int stars = 0; stars <= 2; stars++) {
      CompoundTag tag = save(create(helper, EntityType.ZOMBIE, EntitySpawnReason.NATURAL));
      tag.putString("DeathLootTable", "mineheim-wilds-gametest:one_bone");
      Mob mob = (Mob) load(level, tag, EntitySpawnReason.NATURAL);
      Danger.preset(mob, new Danger(Tier.SWAMP, stars));
      level.addFreshEntity(mob);
      mob.kill(level);
      int bones = 0;
      for (ItemEntity item : helper.getEntities(EntityType.ITEM)) {
        bones += item.getItem().is(Items.BONE) ? item.getItem().getCount() : 0;
        item.discard();
      }
      helper.assertValueEqual(1 + stars, bones, "bones from " + stars + " stars");
      mob.discard();
    }
    helper.succeed();
  }
}
