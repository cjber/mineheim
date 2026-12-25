package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.util.Optional;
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

/** Thrown like an eye of ender, it flies towards the altar of the next boss to defeat. */
public final class CarvedRune extends Item {
  private static final int COOLDOWN = 20;

  CarvedRune(Item.Properties properties) {
    super(properties);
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
      thrower.getCooldowns().addCooldown(thrower.getItemInHand(hand), COOLDOWN);
      AltarSearch.nearest(server, tier.get(), thrower.blockPosition())
          .thenAccept(altar -> fly(server, thrower, hand, altar));
    }
    return InteractionResult.SUCCESS;
  }

  void fly(ServerLevel level, ServerPlayer player, InteractionHand hand, Optional<BlockPos> altar) {
    ItemStack held = player.getItemInHand(hand);
    if (player.isRemoved() || player.level() != level || !held.is(this)) {
      return;
    }
    if (altar.isEmpty()) {
      player.sendOverlayMessage(Component.translatable("rune.mineheim_wilds.nothing_near"));
      return;
    }
    EyeOfEnder rune = new EyeOfEnder(level, player.getX(), player.getY(0.5), player.getZ());
    rune.setItem(held);
    rune.signalTo(Vec3.atLowerCornerOf(altar.get()));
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
    player.awardStat(Stats.ITEM_USED.get(this));
  }
}
