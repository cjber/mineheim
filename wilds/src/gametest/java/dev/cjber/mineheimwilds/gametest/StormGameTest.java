package dev.cjber.mineheimwilds.gametest;

import dev.cjber.mineheimwilds.sea.Sea;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

/** Storms are felt on the open sea and nowhere else. */
public final class StormGameTest {
  private static final String THUNDER = "mineheim-wilds-gametest:thunder";
  private static final String DAY = "mineheim-wilds-gametest:day";

  @GameTest(environment = THUNDER)
  public void stormsFadeInFromTheCoast(GameTestHelper helper) {
    Basin sea = new Basin(helper, 8, 4);
    sea.storm(1, 1);
    sea.fillBiome(Biomes.PLAINS, -96, -1);
    BlockPos coast = new BlockPos((sea.middle.getX() >> 4) * 16, sea.middle.getY(), 4000);
    helper.assertTrue(Sea.storm(sea.level, coast.west(4)) == 0, "calm on land");
    helper.assertTrue(Sea.storm(sea.level, coast.east(4)) == 0, "calm along the coast");
    float half = Sea.storm(sea.level, coast.east(30));
    helper.assertTrue(half > 0.3 && half < 0.7, "half a storm at 30 blocks, not " + half);
    helper.assertTrue(Sea.storm(sea.level, coast.east(52)) == 1, "all of it out at sea");
    sea.storm(1, 0);
    helper.assertTrue(Sea.storm(sea.level, coast.east(52)) == 0.5f, "rain is half a storm");
    sea.storm(0, 0);
    helper.assertTrue(Sea.storm(sea.level, coast.east(52)) == 0, "fair weather is calm");
    helper.succeed();
  }

  @GameTest(environment = THUNDER, maxTicks = 100)
  public void windShovesOnlyACrewedBoat(GameTestHelper helper) {
    Basin sea = new Basin(helper, 9, 20);
    AbstractBoat crewed = sea.boat();
    AbstractBoat empty = sea.boat();
    empty.snapTo(empty.position().add(0, 0, 10));
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    Vec3[] start = new Vec3[2];
    sea.begin(helper)
        .thenIdle(10)
        .thenExecute(() -> {
          // The tests beside this one have changed the weather since.
          sea.storm(1, 1);
          player.startRiding(crewed, true, false);
          start[0] = crewed.position();
          start[1] = empty.position();
        })
        .thenIdle(40)
        .thenExecute(() -> {
          Vec3 moved = crewed.position().subtract(start[0]).multiply(1, 0, 1);
          Vec3 wind = Sea.windDirection(sea.level.getGameTime());
          helper.assertTrue(
              moved.length() > 3 && moved.length() < 40 * Sea.GALE + 0.2,
              "it was shoved " + moved.length() + " blocks");
          helper.assertTrue(moved.normalize().dot(wind) > 0.98, "it went with the wind");
          helper.assertTrue(
              empty.position().subtract(start[1]).horizontalDistance() < 0.1,
              "an empty boat stays where it was left");
          player.stopRiding();
          crewed.discard();
          empty.discard();
          // Thunder still heard when the next tests begin would be taken for their usual weather.
          sea.storm(0, 0);
        })
        .thenSucceed();
  }

  @GameTest(environment = DAY)
  public void windTurnsSlowlyAndNeverStopsABoat(GameTestHelper helper) {
    for (long time = 0; time < 240000; time += 20) {
      double turned = Sea.windDirection(time).dot(Sea.windDirection(time + 1200));
      helper.assertTrue(turned > 0.5, "it turned too far in a minute at " + time);
    }
    double rowing = 0.4;
    helper.assertTrue(rowing - Sea.GALE > rowing / 2, "a rowed boat still makes way against it");
    helper.succeed();
  }

  @GameTest(environment = THUNDER)
  public void lightningSparesVesselsAndTheirCrew(GameTestHelper helper) {
    Basin sea = new Basin(helper, 10, 4);
    AbstractBoat boat = sea.boat();
    ServerPlayer player = sea.player();
    player.startRiding(boat, true, false);
    var bolt = EntityType.LIGHTNING_BOLT.create(sea.level, EntitySpawnReason.COMMAND);
    boat.thunderHit(sea.level, bolt);
    player.thunderHit(sea.level, bolt);
    helper.assertTrue(boat.isAlive() && !boat.isOnFire(), "the boat is unharmed");
    helper.assertTrue(
        !player.isOnFire() && player.getHealth() == player.getMaxHealth(), "so is its crew");

    player.stopRiding();
    player.thunderHit(sea.level, bolt);
    helper.assertFalse(player.isOnFire(), "someone standing at the boat is crew too");
    Vec3 away = sea.surface().add(-20, 0, 0);
    player.snapTo(away.x, away.y, away.z);
    player.thunderHit(sea.level, bolt);
    helper.assertTrue(player.isOnFire(), "a lone swimmer is not spared");
    sea.leave(player);

    sea.fillBiome(Biomes.PLAINS, -96, 96);
    boat.thunderHit(sea.level, bolt);
    helper.assertTrue(boat.isOnFire(), "nor is a boat on a lake");
    boat.discard();
    helper.succeed();
  }
}
