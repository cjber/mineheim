package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The five bosses: their entity types, and how to call one up. */
public final class Bosses {
  // Widths stay under two blocks, so that a path two blocks wide fits them.
  public static final EntityType<Skovhorn> SKOVHORN =
      boss(
          Boss.SKOVHORN,
          EntityType.Builder.of(Skovhorn::new, MobCategory.MONSTER).sized(1.6F, 2.6F));
  public static final EntityType<Rotvid> ROTVID =
      boss(Boss.ROTVID, EntityType.Builder.of(Rotvid::new, MobCategory.MONSTER).sized(1.9F, 4.2F));
  public static final EntityType<Mosekong> MOSEKONG =
      boss(
          Boss.MOSEKONG, EntityType.Builder.of(Mosekong::new, MobCategory.MONSTER).sized(1.95F, 3));
  public static final EntityType<Isgrim> ISGRIM =
      boss(Boss.ISGRIM, EntityType.Builder.of(Isgrim::new, MobCategory.MONSTER).sized(1.6F, 2.1F));
  public static final EntityType<Solbrand> SOLBRAND =
      boss(
          Boss.SOLBRAND,
          EntityType.Builder.of(Solbrand::new, MobCategory.MONSTER).sized(1.9F, 4.6F).fireImmune());

  public static final EntityType<BossMinion> SAPLING =
      minion("sapling", BossMinion.Voice.SAPLING, 0.6F, 1.3F);
  public static final EntityType<BossMinion> WINTER_WOLF =
      minion("winter_wolf", BossMinion.Voice.WINTER_WOLF, 0.6F, 0.85F);

  public static final EntityType<Spell> SPELL =
      register(
          "spell",
          EntityType.Builder.<Spell>of(Spell::new, MobCategory.MISC)
              .sized(0.5F, 0.5F)
              .clientTrackingRange(6)
              .updateInterval(20)
              .noSave()
              .noSummon()
              .noLootTable()
              .fireImmune());

  private static final Map<Boss, EntityType<? extends BossMob>> TYPES =
      new EnumMap<>(
          Map.of(
              Boss.SKOVHORN, SKOVHORN,
              Boss.ROTVID, ROTVID,
              Boss.MOSEKONG, MOSEKONG,
              Boss.ISGRIM, ISGRIM,
              Boss.SOLBRAND, SOLBRAND));

  /** How far from the stone a boss rises: off its step, and inside the ring. */
  private static final double RING_SPOT = 3.5;

  private Bosses() {}

  public static EntityType<? extends BossMob> type(Boss boss) {
    return TYPES.get(boss);
  }

  /**
   * Calls a boss up on an altar's ring floor, across the stone from whoever made the offering. The
   * altar is its home: it guards the land around it, and walks back to it when nobody is left to
   * fight.
   *
   * @return the boss, or null when nothing in the ring leaves it room
   */
  public static @Nullable BossMob summon(
      ServerLevel level, BlockPos altar, Boss boss, Vec3 caller) {
    BossMob mob = type(boss).create(level, EntitySpawnReason.TRIGGERED);
    if (mob == null) {
      return null;
    }
    if (!place(level, mob, altar, caller) || !level.addFreshEntity(mob)) {
      return null;
    }
    mob.rise(level, altar);
    return mob;
  }

  /**
   * Stands a boss on the floor of an altar's ring, across the stone from the caller and facing
   * them, or on the stone where only that is clear.
   *
   * @return whether there was room for it
   */
  static boolean place(ServerLevel level, BossMob mob, BlockPos altar, Vec3 caller) {
    Vec3 foot = Vec3.atBottomCenterOf(altar.below());
    Vec3 top = new Vec3(foot.x, Ground.below(level, foot.x, altar.getY(), foot.z), foot.z);
    Vec3 spot =
        IntStream.range(0, 8)
            .mapToObj(i -> foot.add(new Vec3(RING_SPOT, 0, 0).yRot((float) (i * Math.PI / 4))))
            .map(at -> new Vec3(at.x, floor(level, at, mob.getBbWidth() / 2), at.z))
            .filter(at -> Math.abs(at.y - foot.y) < 1.01 && fits(level, mob, at))
            // The bare floor before anything a player has put on it.
            .max(
                Comparator.<Vec3>comparingInt(at -> at.y - foot.y < 0.2 ? 1 : 0)
                    .thenComparingDouble(caller::distanceToSqr))
            .orElse(fits(level, mob, top) ? top : null);
    if (spot == null) {
      return false;
    }
    mob.snapTo(spot);
    mob.face(caller, 180);
    return true;
  }

  /** The highest ground under a boss's feet: a dirt path lies lower than the cobble beside it. */
  private static double floor(ServerLevel level, Vec3 at, double half) {
    // From just over a whole block, so that a floor laid that high is not taken for none.
    double from = at.y + 1.05;
    return BlockPos.betweenClosedStream(
            BlockPos.containing(at.x - half, at.y, at.z - half),
            BlockPos.containing(at.x + half, at.y, at.z + half))
        .mapToDouble(pos -> Ground.below(level, pos.getX() + 0.5, from, pos.getZ() + 0.5))
        // Over a drop too deep to find its ground it answers with the height it was asked for.
        .filter(y -> y != from)
        .max()
        .orElse(Double.NEGATIVE_INFINITY);
  }

  private static boolean fits(ServerLevel level, BossMob mob, Vec3 at) {
    AABB box = mob.getType().getDimensions().makeBoundingBox(at);
    return level.noCollision(mob, box)
        && level.getEntitiesOfClass(Player.class, box, player -> !player.isSpectator()).isEmpty();
  }

  public static void register() {
    attributes(SKOVHORN, 350, 0.28, 1);
    attributes(ROTVID, 260, 0.2, 2);
    attributes(MOSEKONG, 360, 0.24, 2);
    attributes(ISGRIM, 360, 0.34, 1);
    attributes(SOLBRAND, 450, 0.23, 2);
    minionAttributes(SAPLING, 8, 0.27);
    minionAttributes(WINTER_WOLF, 12, 0.32);

    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
        .register(output -> {
          for (Boss boss : Boss.values()) {
            output.accept(boss.spoil());
          }
        });
    for (Boss boss : Boss.values()) {
      Item egg = egg(boss);
      CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
          .register(output -> output.accept(egg));
    }
  }

  private static Item egg(Boss boss) {
    ResourceKey<Item> key =
        ResourceKey.create(Registries.ITEM, MineheimWilds.id(boss.id() + "_spawn_egg"));
    return Registry.register(
        BuiltInRegistries.ITEM,
        key,
        new SpawnEggItem(new Item.Properties().setId(key).spawnEgg(type(boss))));
  }

  private static <T extends BossMob> EntityType<T> boss(Boss boss, EntityType.Builder<T> builder) {
    return register(boss.id(), builder.clientTrackingRange(10).noLootTable());
  }

  private static EntityType<BossMinion> minion(
      String id, BossMinion.Voice voice, float width, float height) {
    return register(
        id,
        EntityType.Builder.<BossMinion>of(
                (type, level) -> new BossMinion(type, level, voice), MobCategory.MONSTER)
            .sized(width, height)
            .clientTrackingRange(8)
            .noSummon()
            .noLootTable());
  }

  private static <T extends Entity> EntityType<T> register(
      String id, EntityType.Builder<T> builder) {
    ResourceKey<EntityType<?>> key =
        ResourceKey.create(Registries.ENTITY_TYPE, MineheimWilds.id(id));
    return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
  }

  private static void attributes(
      EntityType<? extends BossMob> type, double health, double speed, double step) {
    FabricDefaultAttributeRegistry.register(
        type,
        Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, health)
            .add(Attributes.MOVEMENT_SPEED, speed)
            .add(Attributes.STEP_HEIGHT, step)
            .add(Attributes.FOLLOW_RANGE, BossMob.LEASH)
            .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1));
  }

  private static void minionAttributes(EntityType<BossMinion> type, double health, double speed) {
    AttributeSupplier.Builder attributes =
        Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, health)
            .add(Attributes.MOVEMENT_SPEED, speed)
            // A bite comes without a warning, so it only wears a player down.
            .add(Attributes.ATTACK_DAMAGE, 2)
            .add(Attributes.FOLLOW_RANGE, 40);
    FabricDefaultAttributeRegistry.register(type, attributes);
  }
}
