package dev.cjber.mineheimwilds.mixin;

import dev.cjber.mineheimwilds.journey.Powers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Softens hits on a player with the Bog King's power. */
@Mixin(Player.class)
abstract class PowerPlayerMixin {
  @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
  private float mineheimWilds$soften(float amount, ServerLevel level, DamageSource source) {
    return Powers.softened((Player) (Object) this, source, amount);
  }
}
