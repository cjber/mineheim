package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimwilds.raid.RaidMobs;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Raiders' arrows do not break pots, light campfires or set off TNT. */
@Mixin(Projectile.class)
abstract class ProjectileMixin {
  @ModifyReturnValue(method = "mayInteract", at = @At("RETURN"))
  private boolean mineheimWilds$spareBlocks(boolean may) {
    return may && !RaidMobs.is(((Projectile) (Object) this).getOwner());
  }
}
