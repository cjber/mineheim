package dev.cjber.mineheimwilds.gametest;

import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.nio.file.Path;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;

/** Defeated bosses stay defeated. */
public final class ProgressGameTest {
  @GameTest
  public void defeatIsKnownToTheWholeServer(GameTestHelper helper) {
    MinecraftServer server = helper.getLevel().getServer();
    Progress.get(server).markDefeated(Tier.SWAMP);
    helper.assertTrue(Progress.get(server).defeated(Tier.SWAMP), "the swamp boss is defeated");
    helper.assertTrue(!Progress.get(server).defeated(Tier.MEADOWS), "the others are not");
    helper.succeed();
  }

  @GameTest
  public void defeatIsSavedWithTheWorld(GameTestHelper helper) {
    MinecraftServer server = helper.getLevel().getServer();
    Path folder = server.getWorldPath(LevelResource.ROOT).resolve("progress-test");
    try (SavedDataStorage before =
        new SavedDataStorage(folder, server.getFixerUpper(), server.registryAccess())) {
      Progress progress = before.computeIfAbsent(Progress.TYPE);
      progress.markDefeated(Tier.MEADOWS);
      progress.markDefeated(Tier.PLAINS);
      before.saveAndJoin();
    }
    try (SavedDataStorage after =
        new SavedDataStorage(folder, server.getFixerUpper(), server.registryAccess())) {
      Progress progress = after.computeIfAbsent(Progress.TYPE);
      for (Tier tier : Tier.values()) {
        helper.assertValueEqual(
            tier == Tier.MEADOWS || tier == Tier.PLAINS,
            progress.defeated(tier),
            tier.getSerializedName() + " after a restart");
      }
    }
    helper.succeed();
  }
}
