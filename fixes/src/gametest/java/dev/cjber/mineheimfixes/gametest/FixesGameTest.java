package dev.cjber.mineheimfixes.gametest;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.skill.SkillManager;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/** The fixes against the pack's real mods in a real test world. */
public final class FixesGameTest {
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
}
