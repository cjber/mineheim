package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimwilds.raid.RaidMobs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.TurtleEggBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Raiders do not crush turtle eggs. */
@Mixin(TurtleEggBlock.class)
abstract class TurtleEggBlockMixin {
  @ModifyReturnValue(method = "canDestroyEgg", at = @At("RETURN"))
  private boolean mineheimWilds$spareEggs(boolean can, @Local(argsOnly = true) Entity entity) {
    return can && !RaidMobs.is(entity);
  }
}
