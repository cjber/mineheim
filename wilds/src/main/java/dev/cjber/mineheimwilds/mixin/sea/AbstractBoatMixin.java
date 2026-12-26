package dev.cjber.mineheimwilds.mixin.sea;

import dev.cjber.mineheimwilds.sea.Sea;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
abstract class AbstractBoatMixin {
  @Inject(method = "tick", at = @At("TAIL"))
  private void mineheim_wilds$blow(CallbackInfo info) {
    Sea.blow((AbstractBoat) (Object) this);
  }
}
