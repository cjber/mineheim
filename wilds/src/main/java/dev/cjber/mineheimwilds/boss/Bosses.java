package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.EnumMap;
import java.util.Map;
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
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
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

  private Bosses() {}

  public static EntityType<? extends BossMob> type(Boss boss) {
    return TYPES.get(boss);
  }

  /**
   * Calls a boss up above an altar. The altar is its home: it guards the land around it, and walks
   * back to it when nobody is left to fight.
   *
   * @return the boss, or null when the world did not take it
   */
  public static @Nullable BossMob summon(ServerLevel level, BlockPos altar, Boss boss) {
    BossMob mob = type(boss).create(level, EntitySpawnReason.TRIGGERED);
    if (mob == null) {
      return null;
    }
    double x = altar.getX() + 0.5;
    double z = altar.getZ() + 0.5;
    mob.snapTo(x, Ground.below(level, x, altar.getY() + 1, z), z, 0, 0);
    if (!level.addFreshEntity(mob)) {
      return null;
    }
    mob.rise(level, altar);
    return mob;
  }

  public static void register() {
    attributes(SKOVHORN, 350, 0.28, 1);
    attributes(ROTVID, 420, 0.2, 2);
    attributes(MOSEKONG, 560, 0.24, 2);
    attributes(ISGRIM, 680, 0.34, 1);
    attributes(SOLBRAND, 900, 0.23, 2);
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
            .add(Attributes.KNOCKBACK_RESISTANCE, 1)
            .add(Attributes.ATTACK_KNOCKBACK, 1));
  }

  private static void minionAttributes(EntityType<BossMinion> type, double health, double speed) {
    AttributeSupplier.Builder attributes =
        Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, health)
            .add(Attributes.MOVEMENT_SPEED, speed)
            .add(Attributes.ATTACK_DAMAGE, 3)
            .add(Attributes.FOLLOW_RANGE, 40);
    FabricDefaultAttributeRegistry.register(type, attributes);
  }
}
