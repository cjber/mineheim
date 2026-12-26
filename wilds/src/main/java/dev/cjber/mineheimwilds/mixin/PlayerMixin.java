package dev.cjber.mineheimwilds.mixin;

import dev.cjber.mineheimwilds.Danger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Hits from dangerous mobs on a player, before the difficulty changes them. */
@Mixin(Player.class)
abstract class PlayerMixin {
  @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
  private float mineheimWilds$scaleDamage(float amount, ServerLevel level, DamageSource source) {
    return Danger.scaleDamage(source, amount);
  }
}
