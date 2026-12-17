package dev.cjber.noportalore.mixin;

import dev.cjber.noportalore.PortalRule;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fabric API has no portal event, and every portal block (nether portal, end portal, end gateway)
 * asks Entity#canUsePortal before it starts a teleport, so this one injection covers them all.
 */
@Mixin(Entity.class)
abstract class EntityMixin {
  @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
  private void noportalore$refuseRestricted(
      boolean allowPassengers, CallbackInfoReturnable<Boolean> cir) {
    Entity self = (Entity) (Object) this;
    if (PortalRule.isRestricted(self)) {
      PortalRule.notifyBlocked(self);
      cir.setReturnValue(false);
    }
  }
}
