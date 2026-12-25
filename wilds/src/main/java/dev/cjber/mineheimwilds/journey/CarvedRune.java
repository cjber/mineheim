package dev.cjber.mineheimwilds.journey;

import com.mojang.logging.LogUtils;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Thrown like an eye of ender, it flies towards the altar of the next boss to defeat. */
public final class CarvedRune extends Item {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final int COOLDOWN = 20;

  /** Each player's search while it runs, and afterwards if it found nothing. */
  private static final Map<UUID, AltarSearch> SEARCHES = new HashMap<>();

  CarvedRune(Item.Properties properties) {
    super(properties);
  }

  static void register() {
    ServerPlayerEvents.LEAVE.register(player -> {
      AltarSearch search = SEARCHES.remove(player.getUUID());
      if (search != null) {
        search.stop();
      }
    });
    // Stopping a server does not tell of each player leaving.
    ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
      SEARCHES.values().forEach(AltarSearch::stop);
      SEARCHES.clear();
    });
  }

  @Override
  public InteractionResult use(Level level, Player player, InteractionHand hand) {
    if (level instanceof ServerLevel server && player instanceof ServerPlayer thrower) {
      if (level.dimension() != Level.OVERWORLD) {
        thrower.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.wrong_world"));
        return InteractionResult.FAIL;
      }
      Optional<Tier> tier = AltarSearch.next(Progress.get(server.getServer()));
      if (tier.isEmpty()) {
        thrower.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.all_defeated"));
        return InteractionResult.FAIL;
      }
      return seek(server, thrower, hand, tier.get());
    }
    return InteractionResult.SUCCESS;
  }

  static InteractionResult seek(
      ServerLevel level, ServerPlayer player, InteractionHand hand, Tier tier) {
    AltarSearch last = SEARCHES.get(player.getUUID());
    if (last != null && !last.foundNothing()) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.searching"));
      return InteractionResult.FAIL;
    }
    if (last != null && last.covers(tier, player.blockPosition())) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.nothing_near"));
      return InteractionResult.FAIL;
    }
    player.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN);
    AltarSearch search = new AltarSearch(level, tier, player.blockPosition());
    SEARCHES.put(player.getUUID(), search);
    search
        .run()
        .whenCompleteAsync(
            (altar, failure) -> {
              // Otherwise the player has left.
              if (SEARCHES.get(player.getUUID()) == search) {
                // Not the thrower themselves: a death since then has made a new player.
                finish(
                    level,
                    level.getServer().getPlayerList().getPlayer(player.getUUID()),
                    hand,
                    altar,
                    failure);
              }
            },
            level.getServer());
    return InteractionResult.SUCCESS;
  }

  private static void finish(
      ServerLevel level,
      ServerPlayer player,
      InteractionHand hand,
      @Nullable Optional<BlockPos> altar,
      @Nullable Throwable failure) {
    if (failure != null) {
      SEARCHES.remove(player.getUUID());
      LOGGER.error("The search for an altar near {} failed", player.blockPosition(), failure);
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.failed"));
    } else if (altar.isEmpty()) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.nothing_near"));
    } else {
      SEARCHES.remove(player.getUUID());
      fly(level, player, hand, altar.get());
    }
  }

  private static void fly(
      ServerLevel level, ServerPlayer player, InteractionHand hand, BlockPos altar) {
    if (player.level() != level) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.wrong_world"));
      return;
    }
    ItemStack held = player.getItemInHand(hand);
    if (!held.is(Journey.CARVED_RUNE)) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.not_in_hand"));
      return;
    }
    EyeOfEnder rune = new EyeOfEnder(level, player.getX(), player.getY(0.5), player.getZ());
    rune.setItem(held);
    rune.signalTo(Vec3.atLowerCornerOf(altar));
    level.gameEvent(GameEvent.PROJECTILE_SHOOT, rune.position(), GameEvent.Context.of(player));
    level.addFreshEntity(rune);
    float pitch = Mth.lerp(level.getRandom().nextFloat(), 0.33F, 0.5F);
    level.playSound(
        null,
        player.getX(),
        player.getY(),
        player.getZ(),
        SoundEvents.ENDER_EYE_LAUNCH,
        SoundSource.NEUTRAL,
        1,
        pitch);
    held.consume(1, player);
    player.awardStat(Stats.ITEM_USED.get(Journey.CARVED_RUNE));
  }
}
