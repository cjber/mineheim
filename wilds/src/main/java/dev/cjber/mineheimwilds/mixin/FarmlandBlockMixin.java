package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.cjber.mineheimwilds.raid.RaidMobs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Raiders do not trample fields. */
@Mixin(FarmlandBlock.class)
abstract class FarmlandBlockMixin {
  @WrapWithCondition(
      method = "fallOn",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/block/FarmlandBlock;turnToDirt(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
  private boolean mineheimWilds$spareFields(
      Entity entity, BlockState state, Level level, BlockPos pos) {
    return !RaidMobs.is(entity);
  }
}
