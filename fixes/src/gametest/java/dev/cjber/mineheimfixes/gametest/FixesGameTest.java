package dev.cjber.mineheimfixes.gametest;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.skill.SkillManager;
import com.github.thedeathlycow.thermoo.api.core.v2.TemperatureChange;
import com.github.thedeathlycow.thermoo.api.entity.v1.ThermooAttributes;
import com.github.thedeathlycow.thermoo.impl.core.BuiltinTemperatureSourcesImpl;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** The fixes against the pack's real mods in a real test world. */
public final class FixesGameTest {
  private static final BlockPos FURNACE = new BlockPos(2, 2, 2);

  private static ExperienceType skill(String name) {
    return ExperienceType.byName(name).orElseThrow();
  }

  private static void transfer(GameTestHelper helper, ServerPlayer player, int points) {
    helper
        .getLevel()
        .getServer()
        .getCommands()
        .performPrefixedCommand(
            player.createCommandSourceStack(),
            "experienceskills transfer walking_speed strength " + points);
  }

  private static void assertPoints(GameTestHelper helper, ServerPlayer player, int from, int to) {
    helper.assertValueEqual(
        from, SkillManager.getPoints(player, skill("walking_speed")), "walking speed");
    helper.assertValueEqual(to, SkillManager.getPoints(player, skill("strength")), "strength");
  }

  @GameTest
  public void transferThatWouldCreditNothingTakesNothing(GameTestHelper helper) {
    ServerPlayer player = FakePlayer.get(helper.getLevel());
    SkillManager.setPoints(player, skill("walking_speed"), 3, false);
    SkillManager.setPoints(player, skill("strength"), 0, false);
    transfer(helper, player, 1);
    transfer(helper, player, 1);
    assertPoints(helper, player, 3, 0);
    transfer(helper, player, 2);
    assertPoints(helper, player, 1, 1);
    transfer(helper, player, 100);
    assertPoints(helper, player, 1, 1);
    helper.succeed();
  }

  @GameTest
  public void transferIntoASkillAtItsHighestLevelTakesNothing(GameTestHelper helper) {
    ServerPlayer player = FakePlayer.get(helper.getLevel());
    ExperienceType strength = skill("strength");
    int full = strength.totalPointsForLevel(strength.getMaxLevel());
    SkillManager.setPoints(player, skill("walking_speed"), 10, false);
    SkillManager.setPoints(player, strength, full, false);
    transfer(helper, player, 10);
    assertPoints(helper, player, 10, full);
    helper.succeed();
  }

  /** The Skills screen's preview is the whole of what is credited, past the highest level too. */
  @GameTest
  public void transferOnePointShortOfTheHighestLevelCreditsAllReceived(GameTestHelper helper) {
    ServerPlayer player = FakePlayer.get(helper.getLevel());
    ExperienceType strength = skill("strength");
    int full = strength.totalPointsForLevel(strength.getMaxLevel());
    SkillManager.setPoints(player, skill("walking_speed"), 100, false);
    SkillManager.setPoints(player, strength, full - 1, false);
    transfer(helper, player, 100);
    assertPoints(helper, player, 0, full + 49);
    helper.succeed();
  }

  /** The skills came back with the player, and what they give did not, in some load orders. */
  @GameTest
  public void skillsStillCountAfterDying(GameTestHelper helper) {
    ServerPlayer dead = FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "a"));
    ServerPlayer back = FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "b"));
    ExperienceType vitality = skill("vitality");
    SkillManager.setPoints(dead, vitality, vitality.totalPointsForLevel(40), false);
    ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(dead, back, false);
    helper.assertValueEqual(40, SkillManager.getLevel(back, vitality), "vitality");
    helper.assertValueEqual(28F, back.getMaxHealth(), "most health");
    helper.succeed();
  }

  /** Polymer draws graves in a stand-in world, which fell back to an unsafe one with Thermoo. */
  @GameTest
  public void polymerBuildsItsStandInWorld(GameTestHelper helper) {
    try {
      Object world =
          Class.forName("eu.pb4.polymer.common.impl.FakeWorld")
              .getField("INSTANCE_REGULAR")
              .get(null);
      helper.assertTrue(world != null, "Polymer's stand-in world failed to build");
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
    helper.succeed();
  }

  /** How many of 200 chills from the weather reach someone with these resistances. */
  private static int chills(GameTestHelper helper, double frost, double environmentFrost) {
    LivingEntity villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, FURNACE);
    villager.getAttribute(ThermooAttributes.FROST_RESISTANCE).setBaseValue(frost);
    villager
        .getAttribute(ThermooAttributes.ENVIRONMENT_FROST_RESISTANCE)
        .setBaseValue(environmentFrost);
    TemperatureChange weather =
        new BuiltinTemperatureSourcesImpl(helper.getLevel().registryAccess()).environment();
    int chills = 0;
    for (int i = 0; i < 200; i++) {
      chills -= weather.applyReduction(villager, -1);
    }
    return chills;
  }

  /** Thermoo kept the weather from anyone with frost resistance, so soaked fur never let it in. */
  @GameTest
  public void onlyResistanceToTheWeatherKeepsItOut(GameTestHelper helper) {
    helper.assertValueEqual(200, chills(helper, 5, 0), "chills through soaked fur");
    helper.assertValueEqual(0, chills(helper, 5, 1), "chills through dry fur");
    int half = chills(helper, 2, 0.5);
    helper.assertTrue(half > 50 && half < 150, "chills through a fur coat: " + half);
    helper.succeed();
  }

  private static LivingEntity bystander(GameTestHelper helper, double blocksAway) {
    Vec3 centre = Vec3.atBottomCenterOf(FURNACE);
    return helper.spawnWithNoFreeWill(
        EntityType.VILLAGER, new Vec3(centre.x + blocksAway, centre.y, centre.z));
  }

  private static void light(GameTestHelper helper) {
    for (int x = 0; x < 6; x++) {
      for (int z = 1; z < 4; z++) {
        helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
      }
    }
    helper.setBlock(FURNACE, Blocks.FURNACE);
    FurnaceBlockEntity furnace = helper.getBlockEntity(FURNACE, FurnaceBlockEntity.class);
    furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
    furnace.setItem(1, new ItemStack(Items.COAL, 8));
  }

  private static boolean smoked(LivingEntity entity) {
    return entity.getActiveEffects().stream()
        .anyMatch(effect ->
            effect.is(
                BuiltInRegistries.MOB_EFFECT
                    .get(Identifier.fromNamespaceAndPath("firewood", "smoke_inhalation"))
                    .orElseThrow()));
  }

  /**
   * What the guide says about Smoky Firewood: in the open, stand a block back from a lit furnace.
   */
  @GameTest(skyAccess = true, maxTicks = 200)
  public void openAirFurnaceSmokeReachesOnlyTheBlockBesideIt(GameTestHelper helper) {
    light(helper);
    LivingEntity touching = bystander(helper, 0.8);
    LivingEntity back = bystander(helper, 2.0);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(touching), "no smoke against the furnace");
          helper.assertFalse(smoked(back), "smoke a block back from the furnace");
          helper.succeed();
        });
  }

  @GameTest(skyAccess = true, maxTicks = 200)
  public void chimneyWithAnOutletKeepsSmokeOffTheFurnace(GameTestHelper helper) {
    light(helper);
    Block pipe =
        BuiltInRegistries.BLOCK.getValue(
            Identifier.fromNamespaceAndPath("firewood", "metal_smoke_pipe"));
    helper.setBlock(FURNACE.above(1), pipe);
    helper.setBlock(FURNACE.above(2), pipe);
    helper.setBlock(
        FURNACE.above(3),
        BuiltInRegistries.BLOCK.getValue(
            Identifier.fromNamespaceAndPath("firewood", "metal_chimney_cap")));
    LivingEntity touching = bystander(helper, 0.8);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertFalse(smoked(touching), "smoke beside a furnace with a chimney");
          helper.succeed();
        });
  }

  /** A closed stone room, 7 by 5 by 5 outside, with its floor at the light's floor. */
  private static void seal(GameTestHelper helper) {
    for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 6, 5, 4)) {
      boolean shell =
          pos.getX() == 0
              || pos.getX() == 6
              || pos.getY() == 1
              || pos.getY() == 5
              || pos.getZ() == 0
              || pos.getZ() == 4;
      if (shell) {
        helper.setBlock(pos.immutable(), Blocks.STONE);
      }
    }
  }

  private static LivingEntity villager(GameTestHelper helper, double x, double y, double z) {
    return helper.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(x, y, z));
  }

  /** Smoke reaches the one inside, and neither the one on the roof nor the one past the wall. */
  private static void assertSmokeStaysIn(GameTestHelper helper) {
    helper.setBlock(new BlockPos(7, 1, 2), Blocks.STONE);
    LivingEntity inside = villager(helper, 4.5, 2, 2.5);
    LivingEntity roof = villager(helper, 4.5, 6, 2.5);
    LivingEntity beyond = villager(helper, 7.5, 2, 2.5);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(inside), "no smoke inside the room");
          helper.assertFalse(smoked(roof), "smoke through the roof");
          helper.assertFalse(smoked(beyond), "smoke through the wall");
          helper.succeed();
        });
  }

  /**
   * The guide's warning: with no way up for the smoke, standing back does not help. Under a test's
   * ceiling smoke cannot rise away, so only the walls and the roof hold it.
   */
  @GameTest(maxTicks = 200)
  public void sealedRoomFurnaceSmokesOnlyThatRoom(GameTestHelper helper) {
    light(helper);
    seal(helper);
    assertSmokeStaysIn(helper);
  }

  @GameTest(maxTicks = 200)
  public void sealedRoomCampfireSmokesOnlyThatRoom(GameTestHelper helper) {
    seal(helper);
    helper.setBlock(FURNACE, Blocks.CAMPFIRE);
    assertSmokeStaysIn(helper);
  }

  /** Daylight through a skylight is no way out. */
  @GameTest(skyAccess = true, maxTicks = 200)
  public void skylightHoldsTheSmokeIn(GameTestHelper helper) {
    light(helper);
    seal(helper);
    for (BlockPos pos : BlockPos.betweenClosed(3, 5, 1, 5, 5, 3)) {
      helper.setBlock(pos.immutable(), Blocks.GLASS);
    }
    assertSmokeStaysIn(helper);
  }

  private static void door(GameTestHelper helper, boolean open) {
    BlockState door =
        Blocks.OAK_DOOR
            .defaultBlockState()
            .setValue(DoorBlock.FACING, Direction.EAST)
            .setValue(DoorBlock.OPEN, open);
    helper.setBlock(new BlockPos(6, 2, 2), door);
    helper.setBlock(new BlockPos(6, 3, 2), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
  }

  @GameTest(maxTicks = 200)
  public void closedDoorHoldsTheSmokeIn(GameTestHelper helper) {
    seal(helper);
    helper.setBlock(FURNACE, Blocks.CAMPFIRE);
    door(helper, false);
    assertSmokeStaysIn(helper);
  }

  @GameTest(maxTicks = 200)
  public void panedWindowHoldsTheSmokeIn(GameTestHelper helper) {
    seal(helper);
    helper.setBlock(FURNACE, Blocks.CAMPFIRE);
    helper.setBlock(
        new BlockPos(6, 3, 2),
        Blocks.GLASS_PANE
            .defaultBlockState()
            .setValue(IronBarsBlock.NORTH, true)
            .setValue(IronBarsBlock.SOUTH, true));
    assertSmokeStaysIn(helper);
  }

  @GameTest(maxTicks = 200)
  public void openDoorLetsTheSmokeIntoTheNextRoom(GameTestHelper helper) {
    seal(helper);
    helper.setBlock(FURNACE, Blocks.CAMPFIRE);
    door(helper, true);
    helper.setBlock(new BlockPos(7, 1, 2), Blocks.STONE);
    LivingEntity next = villager(helper, 7.5, 2, 2.5);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(next), "no smoke through an open door");
          helper.succeed();
        });
  }

  @GameTest(skyAccess = true, maxTicks = 200)
  public void smokeFromAnOpenDoorRisesAway(GameTestHelper helper) {
    seal(helper);
    helper.setBlock(FURNACE, Blocks.CAMPFIRE);
    door(helper, true);
    assertSmokeStaysIn(helper);
  }

  /** Smoky Firewood lets furnace smoke rise through slabs, to gather under the next roof. */
  @GameTest(maxTicks = 200)
  public void slabFloorKeepsSmokeFromTheRoomUpstairs(GameTestHelper helper) {
    light(helper);
    seal(helper);
    for (BlockPos pos : BlockPos.betweenClosed(1, 5, 1, 5, 5, 3)) {
      helper.setBlock(pos.immutable(), Blocks.OAK_SLAB);
      helper.setBlock(pos.above(2), Blocks.STONE);
    }
    LivingEntity inside = villager(helper, 4.5, 2, 2.5);
    LivingEntity upstairs = helper.spawnWithNoFreeWill(EntityType.CHICKEN, new Vec3(3.5, 5.5, 2.5));
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(inside), "no smoke inside the room");
          helper.assertFalse(smoked(upstairs), "smoke through a slab floor");
          helper.succeed();
        });
  }

  /** Smoke lies on a carpet, and is not held under it. */
  @GameTest(maxTicks = 200)
  public void carpetDoesNotHoldTheSmokeDown(GameTestHelper helper) {
    light(helper);
    seal(helper);
    for (BlockPos pos : BlockPos.betweenClosed(1, 2, 1, 5, 2, 3)) {
      if (!pos.equals(FURNACE)) {
        helper.setBlock(pos.immutable(), Blocks.WHITE_CARPET);
      }
    }
    helper.setBlock(new BlockPos(4, 2, 2), Blocks.STONE);
    LivingEntity raised = villager(helper, 4.5, 3, 2.5);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(raised), "no smoke above a carpet");
          helper.succeed();
        });
  }

  /** A chimney with no cap still smokes the room its fire is in, and not the roof around it. */
  @GameTest(skyAccess = true, maxTicks = 200)
  public void uncappedChimneySmokesOnlyItsRoom(GameTestHelper helper) {
    light(helper);
    seal(helper);
    Block pipe =
        BuiltInRegistries.BLOCK.getValue(
            Identifier.fromNamespaceAndPath("firewood", "metal_smoke_pipe"));
    for (int y = 3; y <= 6; y++) {
      helper.setBlock(new BlockPos(2, y, 2), pipe);
    }
    assertSmokeStaysIn(helper);
  }

  /** A furnace built into a wall, its top covered, smokes from its face and not out of its back. */
  @GameTest(maxTicks = 200)
  public void furnaceInAWallSmokesFromItsFace(GameTestHelper helper) {
    light(helper);
    seal(helper);
    helper.setBlock(FURNACE, Blocks.AIR);
    BlockPos wall = new BlockPos(6, 2, 2);
    helper.setBlock(
        wall, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.WEST));
    FurnaceBlockEntity furnace = helper.getBlockEntity(wall, FurnaceBlockEntity.class);
    furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
    furnace.setItem(1, new ItemStack(Items.COAL, 8));
    assertSmokeStaysIn(helper);
  }
}
