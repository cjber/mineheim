package dev.cjber.mineheimwilds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.raid.RaidMobs;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import org.jspecify.annotations.Nullable;

/**
 * How dangerous one hostile mob is. It is decided when the mob first enters a world, then stays
 * with the mob when it is saved, changes dimension, converts or splits.
 */
public record Danger(Tier tier, int stars) {
  /** Mobs with strength of their own: they keep it, and never have stars. */
  public static final TagKey<EntityType<?>> BOSSES =
      TagKey.create(Registries.ENTITY_TYPE, MineheimWilds.id("bosses"));

  private static final int MAX_STARS = 2;

  private static final Codec<Danger> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  Tier.CODEC.fieldOf("tier").forGetter(Danger::tier),
                  Codec.intRange(0, MAX_STARS).fieldOf("stars").forGetter(Danger::stars))
              .apply(instance, Danger::new));

  private static final StreamCodec<ByteBuf, Danger> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

  private static final AttachmentType<Danger> TYPE =
      AttachmentRegistry.create(
          MineheimWilds.id("danger"),
          builder ->
              builder
                  .persistent(CODEC)
                  .copyOnDeath()
                  .syncWith(STREAM_CODEC, AttachmentSyncPredicate.all()));

  private static final Identifier HEALTH_MODIFIER = MineheimWilds.id("danger_health");
  private static final Identifier SIZE_MODIFIER = MineheimWilds.id("danger_size");

  public static @Nullable Danger of(Entity entity) {
    return entity.getAttached(TYPE);
  }

  /** Decides a mob's danger ahead of time. Call it before the mob is added to a world. */
  public static void preset(Mob mob, Danger danger) {
    mob.setAttached(TYPE, danger);
  }

  /** The danger of a new mob of this tier, with a chance of stars. */
  public static Danger roll(Tier tier, RandomSource random) {
    float roll = random.nextFloat();
    if (roll < tier.twoStarChance()) {
      return new Danger(tier, 2);
    }
    return new Danger(tier, roll < tier.twoStarChance() + tier.oneStarChance() ? 1 : 0);
  }

  public float health() {
    return tier.health() * (1 + stars);
  }

  public float damage() {
    return tier.damage() * (1 + stars * 0.5F);
  }

  public int drops() {
    return 1 + stars;
  }

  public float size() {
    return 1 + stars * 0.1F;
  }

  static void register() {
    // Every way into a world ends here: spawns, structures, commands, conversions and loading.
    ServerEntityEvents.ENTITY_LOAD.register(Danger::onLoad);
  }

  private static void onLoad(Entity entity, ServerLevel level) {
    if (!(entity instanceof Mob mob)) {
      return;
    }
    if (!(mob instanceof Enemy) || mob.is(BOSSES)) {
      // A cured zombie villager arrives with the mark of the zombie it was.
      mob.removeAttached(TYPE);
      return;
    }
    if (of(mob) == null) {
      Tiers.at(level, mob.blockPosition())
          .ifPresent(tier -> {
            // The rider of a spider from a spawner has a spawn reason of its own.
            Entity vehicle = mob.getVehicle();
            boolean plain = neverStarred(mob) || (vehicle != null && neverStarred(vehicle));
            preset(mob, plain ? new Danger(tier, 0) : roll(tier, level.getRandom()));
          });
    }
    Danger danger = of(mob);
    if (danger != null) {
      danger.strengthen(mob, level);
    }
  }

  /**
   * A mob farm must not make stars. A mob that comes through a portal, or is called to help
   * another, may have come from a spawner that is no longer known, so it has none either.
   */
  private static boolean neverStarred(Entity entity) {
    EntitySpawnReason reason = entity.spawnReason();
    return reason != null
        && (EntitySpawnReason.isSpawner(reason)
            || reason == EntitySpawnReason.DIMENSION_TRAVEL
            || reason == EntitySpawnReason.REINFORCEMENT);
  }

  private void strengthen(Mob mob, ServerLevel level) {
    AttributeInstance maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
    if (health() == 1 || maxHealth == null || maxHealth.hasModifier(HEALTH_MODIFIER)) {
      return;
    }
    float healthy = mob.getHealth() / mob.getMaxHealth();
    maxHealth.addPermanentModifier(multiply(HEALTH_MODIFIER, health()));
    mob.setHealth(healthy * mob.getMaxHealth());

    AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
    // Under a low ceiling the game would push a bigger mob into the floor, so it keeps its size.
    // A raider keeps it as well, or it would be too tall for a door.
    if (stars > 0
        && !RaidMobs.is(mob)
        && scale != null
        && level.noCollision(
            mob, mob.getDimensions(mob.getPose()).scale(size()).makeBoundingBox(mob.position()))) {
      scale.addPermanentModifier(multiply(SIZE_MODIFIER, size()));
    }
  }

  private static AttributeModifier multiply(Identifier id, float factor) {
    return new AttributeModifier(id, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
  }

  /**
   * The damage a hit deals once its attacker's danger counts. The attacker is whoever is behind the
   * hit, so arrows, potions and creeper blasts are included. Thorns only return a blow and stay as
   * they are.
   */
  public static float scaleDamage(DamageSource source, float amount) {
    Entity attacker = source.getEntity();
    Danger danger = attacker == null ? null : of(attacker);
    return danger == null || source.is(DamageTypes.THORNS) ? amount : amount * danger.damage();
  }
}
