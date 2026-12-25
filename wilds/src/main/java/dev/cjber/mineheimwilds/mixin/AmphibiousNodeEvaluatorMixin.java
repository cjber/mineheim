package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimwilds.raid.RaidMobs;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The drowned keep to water, and lose their way over land. In a raid they come by the shortest way.
 */
@Mixin(AmphibiousNodeEvaluator.class)
abstract class AmphibiousNodeEvaluatorMixin {
  @ModifyExpressionValue(
      method = "prepare",
      at = {
        @At(value = "CONSTANT", args = "floatValue=6"),
        @At(value = "CONSTANT", args = "floatValue=4")
      })
  private float mineheimWilds$raidersWalk(float cost, @Local(argsOnly = true) Mob mob) {
    return RaidMobs.is(mob) ? 0 : cost;
  }
}
