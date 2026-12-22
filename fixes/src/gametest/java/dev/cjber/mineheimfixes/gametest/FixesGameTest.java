package dev.cjber.mineheimfixes.gametest;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.skill.SkillManager;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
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

  /** The guide's warning: with no way up for the smoke, standing back does not help. */
  @GameTest(maxTicks = 200)
  public void sealedRoomFurnaceSmokesTheWholeRoom(GameTestHelper helper) {
    light(helper);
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
    LivingEntity back = bystander(helper, 2.0);
    helper.runAfterDelay(
        60,
        () -> {
          helper.assertTrue(smoked(back), "no smoke across a sealed room");
          helper.succeed();
        });
  }
}
