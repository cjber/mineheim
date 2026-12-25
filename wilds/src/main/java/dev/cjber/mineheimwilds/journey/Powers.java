package dev.cjber.mineheimwilds.journey;

import com.mojang.logging.LogUtils;
import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.StringUtil;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

/** The powers of the bosses: one held at a time, called by key, decided by the server. */
public final class Powers {
  public static final AttachmentType<Power> POWER =
      AttachmentRegistry.create(
          MineheimWilds.id("power"),
          builder ->
              builder
                  .persistent(Power.CODEC)
                  .copyOnDeath()
                  .syncWith(Power.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

  private static final Logger LOGGER = LogUtils.getLogger();

  static final float MOSEKONG_DAMAGE = 0.5F;

  /** How often the attributes are brought in line, for a relog and for nightfall. */
  private static final int REFRESH_TICKS = 20;

  private record Change(
      Boss boss, Identifier attribute, double amount, Operation operation, boolean nightOnly) {
    AttributeModifier modifier() {
      return new AttributeModifier(MineheimWilds.id("power/" + boss.id()), amount, operation);
    }
  }

  private static final List<Change> CHANGES = changes();

  private Powers() {}

  private static List<Change> changes() {
    List<Change> changes = new ArrayList<>();
    // The costs Stamina Attributes gives each action. Without that mod they do not exist.
    for (String action :
        List.of(
            "sprinting_tick",
            "swimming_tick",
            "walking_underwater_tick",
            "walking_in_water_tick",
            "climbing_tick",
            "sneaking_tick",
            "walking_tick",
            "jumping_action",
            "sprint_jumping_action",
            "attack_blocking_action",
            "attacking_action",
            "block_breaking_action",
            "item_use")) {
      changes.add(
          new Change(
              Boss.SKOVHORN,
              Identifier.fromNamespaceAndPath("staminaattributes", action + "_stamina_cost"),
              -0.7,
              Operation.ADD_MULTIPLIED_TOTAL,
              false));
    }
    changes.add(vanilla(Boss.ROTVID, "block_break_speed", 0.5, Operation.ADD_MULTIPLIED_TOTAL));
    changes.add(vanilla(Boss.ROTVID, "armor", 4, Operation.ADD_VALUE));
    changes.add(
        new Change(
            Boss.ISGRIM,
            Identifier.withDefaultNamespace("movement_speed"),
            0.2,
            Operation.ADD_MULTIPLIED_TOTAL,
            true));
    // Frostiful's cold is Thermoo's temperature. These are the highest values it accepts.
    changes.add(
        new Change(
            Boss.ISGRIM,
            Identifier.fromNamespaceAndPath("thermoo", "frost_resistance"),
            10,
            Operation.ADD_VALUE,
            false));
    changes.add(
        new Change(
            Boss.ISGRIM,
            Identifier.fromNamespaceAndPath("thermoo", "environment_frost_resistance"),
            1,
            Operation.ADD_VALUE,
            false));
    changes.add(vanilla(Boss.SOLBRAND, "attack_damage", 0.25, Operation.ADD_MULTIPLIED_TOTAL));
    return List.copyOf(changes);
  }

  private static Change vanilla(Boss boss, String attribute, double amount, Operation operation) {
    return new Change(boss, Identifier.withDefaultNamespace(attribute), amount, operation, false);
  }

  static void register() {
    ServerLifecycleEvents.SERVER_STARTED.register(server -> {
      List<Identifier> missing = missing(FabricLoader.getInstance()::isModLoaded);
      if (!missing.isEmpty()) {
        LOGGER.warn("Boss powers do less, their mods no longer have the attributes {}", missing);
      }
    });
    PayloadTypeRegistry.serverboundPlay().register(CallPowerPayload.TYPE, CallPowerPayload.CODEC);
    ServerPlayNetworking.registerGlobalReceiver(
        CallPowerPayload.TYPE, (payload, context) -> call(context.player()));
    ServerTickEvents.END_SERVER_TICK.register(
        server -> server.getPlayerList().getPlayers().forEach(Powers::tick));
    ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
        !(source.is(DamageTypeTags.IS_FIRE) && has(entity, Boss.SOLBRAND)));
    ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
      if (entity instanceof ServerPlayer player) {
        end(player);
      }
    });
  }

  /** The attributes the powers change that a loaded mod should have but does not. */
  static List<Identifier> missing(Predicate<String> loaded) {
    return CHANGES.stream()
        .map(Change::attribute)
        .filter(id -> loaded.test(id.getNamespace()))
        .filter(id -> !BuiltInRegistries.ATTRIBUTE.containsKey(id))
        .toList();
  }

  public static Optional<Power> held(Player player) {
    return Optional.ofNullable(player.getAttached(POWER));
  }

  /** Whether an entity is a player with this boss's power active. */
  public static boolean has(LivingEntity entity, Boss boss) {
    return entity instanceof Player player
        && held(player)
            .filter(power -> power.boss() == boss && power.active(now(player)))
            .isPresent();
  }

  /** What is left of a hit from a mob or another player. */
  public static float softened(LivingEntity entity, DamageSource source, float amount) {
    return source.getEntity() != null && has(entity, Boss.MOSEKONG)
        ? amount * MOSEKONG_DAMAGE
        : amount;
  }

  private static long now(Player player) {
    return player.level().getGameTime();
  }

  static void take(ServerPlayer player, Boss boss) {
    long now = now(player);
    Optional<Power> held = held(player);
    if (held.isPresent() && held.get().active(now)) {
      say(player, "power.mineheim_wilds.still_active", held.get());
      return;
    }
    Power power = new Power(boss.tier(), 0, held.map(Power::readyAt).orElse(0L));
    if (!held.equals(Optional.of(power))) {
      player.setAttached(POWER, power);
      play(player, SoundEvents.TOTEM_USE, 0.4F, 0.6F);
      player
          .level()
          .sendParticles(
              ParticleTypes.ENCHANT,
              player.getX(),
              player.getY(1),
              player.getZ(),
              40,
              0.4,
              0.6,
              0.4,
              0.5);
    }
    player.sendOverlayMessage(
        Component.translatable(
            "power.mineheim_wilds.taken",
            power.title(),
            Component.keybind("key.mineheim_wilds.call_power")));
  }

  static void call(ServerPlayer player) {
    if (!player.isAlive() || player.isSpectator()) {
      return;
    }
    long now = now(player);
    Power power = player.getAttached(POWER);
    if (power == null) {
      player.sendOverlayMessage(Component.translatable("power.mineheim_wilds.none"));
    } else if (power.active(now)) {
      say(player, "power.mineheim_wilds.still_active", power);
    } else if (!power.ready(now)) {
      say(player, "power.mineheim_wilds.resting", power);
    } else {
      player.setAttached(POWER, power.called(now));
      refresh(player);
      player.sendOverlayMessage(
          Component.translatable("power.mineheim_wilds.called", power.title()));
      play(player, voice(power.boss()), 1, 0.7F);
      play(player, SoundEvents.TRIDENT_THUNDER.value(), 0.4F, 1.4F);
      player
          .level()
          .sendParticles(
              ParticleTypes.TRIAL_OMEN,
              player.getX(),
              player.getY(0.1),
              player.getZ(),
              40,
              0.6,
              0.1,
              0.6,
              0.05);
    }
  }

  private static SoundEvent voice(Boss boss) {
    return switch (boss) {
      case SKOVHORN -> SoundEvents.RAVAGER_ROAR;
      case ROTVID -> SoundEvents.CREAKING_ACTIVATE;
      case MOSEKONG -> SoundEvents.FROG_LONG_JUMP;
      case ISGRIM -> SoundEvents.POLAR_BEAR_WARNING;
      case SOLBRAND -> SoundEvents.BLAZE_SHOOT;
    };
  }

  private static void end(ServerPlayer player) {
    held(player)
        .filter(power -> power.active(now(player)))
        .ifPresent(power -> player.setAttached(POWER, power.ended(now(player))));
  }

  static void tick(ServerPlayer player) {
    Power power = player.getAttached(POWER);
    if (power == null) {
      return;
    }
    long now = now(player);
    if (now == power.activeUntil()) {
      refresh(player);
      say(player, "power.mineheim_wilds.ended", power);
      play(player, SoundEvents.BEACON_DEACTIVATE, 0.5F, 1.2F);
    } else if (now == power.readyAt()) {
      say(player, "power.mineheim_wilds.ready", power);
      play(player, SoundEvents.BEACON_POWER_SELECT, 0.5F, 1.2F);
    } else if (player.tickCount % REFRESH_TICKS == 0) {
      refresh(player);
    }
  }

  static void refresh(ServerPlayer player) {
    for (Change change : CHANGES) {
      BuiltInRegistries.ATTRIBUTE
          .get(change.attribute())
          .map(player::getAttribute)
          .ifPresent(attribute -> apply(player, change, attribute));
    }
    if (has(player, Boss.ISGRIM)) {
      player.setTicksFrozen(0);
    }
  }

  private static void apply(ServerPlayer player, Change change, AttributeInstance attribute) {
    AttributeModifier modifier = change.modifier();
    boolean wanted =
        has(player, change.boss()) && (!change.nightOnly() || player.level().isDarkOutside());
    if (!wanted) {
      attribute.removeModifier(modifier.id());
    } else if (!attribute.hasModifier(modifier.id())) {
      attribute.addTransientModifier(modifier);
    }
  }

  private static void say(ServerPlayer player, String key, Power power) {
    player.sendOverlayMessage(
        Component.translatable(
            key, power.title(), StringUtil.formatTickDuration(power.remaining(now(player)), 20)));
  }

  private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
    player
        .level()
        .playSound(
            null,
            player.getX(),
            player.getY(),
            player.getZ(),
            sound,
            SoundSource.PLAYERS,
            volume,
            pitch);
  }
}
