package dev.cjber.mineheimwilds.mixin.sea;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class EntityMixin {
  /** Lightning at sea neither burns nor sinks a vessel, nor hurts whoever sits in it. */
  @Inject(method = "thunderHit", at = @At("HEAD"), cancellable = true)
  private void mineheim_wilds$spareVessels(
      ServerLevel level, LightningBolt bolt, CallbackInfo info) {
    if (((Entity) (Object) this).getRootVehicle() instanceof AbstractBoat) {
      info.cancel();
    }
  }
}
