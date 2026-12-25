package dev.cjber.mineheimwilds.raid;

import dev.cjber.mineheimwilds.Danger;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.mixin.MobAccessor;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.RemoveBlockGoal;
import net.minecraft.world.entity.ai.util.GoalUtils;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.pathfinder.PathType;
import org.jspecify.annotations.Nullable;

/** The mobs of a raid: they seek the players, and break wooden doors but no other block. */
public final class RaidMobs {
  /** Far enough to walk to the players from where a wave gathers, around what is in the way. */
  static final double SEEKING_RANGE = 64;

  private static final AttachmentType<UUID> RAID =
      AttachmentRegistry.create(
          MineheimWilds.id("raid"), builder -> builder.persistent(UUIDUtil.CODEC).copyOnDeath());

  private static final ResourceKey<BannerPattern> RAVEN =
      ResourceKey.create(Registries.BANNER_PATTERN, MineheimWilds.id("raven"));

  private RaidMobs() {}

  static void register() {
    // The class loads here, so its attachment is known before the first world is read.
  }

  /** The raid a mob came with, also after it has turned into another mob or split. */
  static @Nullable UUID raid(Entity entity) {
    return entity.getAttached(RAID);
  }

  public static boolean is(@Nullable Entity entity) {
    return entity != null && entity.hasAttached(RAID);
  }

  static @Nullable Mob spawn(
      ServerLevel level, EntityType<?> type, BlockPos pos, UUID raid, Tier tier) {
    if (!(type.create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) {
      return null;
    }
    mob.setAttached(RAID, raid);
    Danger.preset(mob, Danger.roll(tier, level.getRandom()));
    mob.snapTo(pos, level.getRandom().nextFloat() * 360, 0);
    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
    // A mob on a chicken sees no farther than the chicken, and would never find the players.
    mob.getRootVehicle()
        .getSelfAndPassengers()
        .filter(partner -> partner != mob)
        .toList()
        .forEach(Entity::discard);
    // Mobs that stay do not count towards the mob cap. The raid takes them away when it ends.
    mob.setPersistenceRequired();
    mob.setCanPickUpLoot(false);
    if (mob instanceof Raider illager) {
      // A village raid nearby would lead it away.
      illager.setCanJoinRaid(false);
    }
    AttributeInstance range = mob.getAttribute(Attributes.FOLLOW_RANGE);
    if (range != null) {
      range.setBaseValue(SEEKING_RANGE);
    }
    level.addFreshEntity(mob);
    return mob;
  }

  /** Goals are not saved, so every raider gets these each time it enters the world. */
  static void prepare(Mob mob) {
    mob.removeAllGoals(goal -> goal instanceof RemoveBlockGoal || goal instanceof BreakDoorGoal);
    if (GoalUtils.hasGroundPathNavigation(mob)) {
      mob.getNavigation().setCanOpenDoors(true);
      // Paths lead straight through the boards under a window, where a mob gets stuck.
      mob.setPathfindingMalus(PathType.TRAPDOOR, 8);
      ((MobAccessor) mob).getGoalSelector().addGoal(1, new BreakWoodenDoorGoal(mob));
    }
  }

  /** Sends a raider after the nearest player, or to the home while there is nobody to fight. */
  static void direct(Mob mob, List<ServerPlayer> defenders, BlockPos home) {
    LivingEntity target = mob.getTarget();
    if (target != null && target.isAlive() && !is(target)) {
      return;
    }
    ServerPlayer nearest = null;
    for (ServerPlayer player : defenders) {
      if (nearest == null || mob.distanceToSqr(player) < mob.distanceToSqr(nearest)) {
        nearest = player;
      }
    }
    mob.setTarget(nearest);
    if (nearest == null && mob.getNavigation().isDone()) {
      mob.getNavigation().moveTo(home.getX(), home.getY(), home.getZ(), 1);
    }
  }

  static void giveBanner(Mob mob, Item color, boolean drops) {
    HolderGetter<BannerPattern> patterns =
        mob.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
    ItemStack banner = new ItemStack(color);
    banner.set(
        DataComponents.BANNER_PATTERNS,
        new BannerPatternLayers.Builder()
            .add(patterns.getOrThrow(BannerPatterns.TRIANGLES_BOTTOM), DyeColor.BLACK)
            .add(patterns.getOrThrow(RAVEN), DyeColor.BLACK)
            .build());
    banner.set(
        DataComponents.ITEM_NAME, Component.translatable("block.mineheim_wilds.raven_banner"));
    mob.setItemSlot(EquipmentSlot.HEAD, banner);
    mob.setDropChance(EquipmentSlot.HEAD, drops ? 2 : 0);
  }

  static void vanish(ServerLevel level, Entity entity) {
    level.sendParticles(
        ParticleTypes.POOF,
        entity.getX(),
        entity.getY(0.5),
        entity.getZ(),
        12,
        entity.getBbWidth() / 2,
        entity.getBbHeight() / 4,
        entity.getBbWidth() / 2,
        0.02);
    entity.discard();
  }

  /** Vanilla's goal also takes copper doors, which open by hand too. */
  private static final class BreakWoodenDoorGoal extends BreakDoorGoal {
    BreakWoodenDoorGoal(Mob mob) {
      super(mob, difficulty -> true);
    }

    @Override
    public boolean canUse() {
      return super.canUse() && wooden();
    }

    /** The defenders may put something stronger in its place while it is being broken. */
    @Override
    public boolean canContinueToUse() {
      return super.canContinueToUse() && wooden();
    }

    private boolean wooden() {
      return mob.level().getBlockState(doorPos).is(BlockTags.WOODEN_DOORS);
    }
  }
}
