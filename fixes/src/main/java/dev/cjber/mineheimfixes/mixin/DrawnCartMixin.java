package dev.cjber.mineheimfixes.mixin;

import net.jmb19905.niftycarts.util.NiftyWorld;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A cart is not a passenger of what pulls it, so a portal checks the puller alone and the cart then
 * moves the whole distance after it, metal and all. The cart is unhitched and stays by the portal.
 */
@Mixin({Entity.class, ServerPlayer.class})
abstract class DrawnCartMixin {
  @Inject(method = "teleport", at = @At("HEAD"))
  private void mineheim$leaveCartBehind(
      TeleportTransition transition, CallbackInfoReturnable<?> callback) {
    Entity self = (Entity) (Object) this;
    if (self.level() instanceof ServerLevel level) {
      NiftyWorld.get(level)
          .getDrawn(self)
          .filter(cart -> cart.getPulling() == self)
          .ifPresent(cart -> cart.setPulling(null));
    }
  }
}
