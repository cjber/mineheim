package dev.cjber.mineheimfixes.mixin;

import com.firewood.world.BurnerEffects;
import com.firewood.world.VentilationHelper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimfixes.TrappedSmoke;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Smoky Firewood harms everyone in a box around trapped smoke, through walls and roofs. Only those
 * the smoke can drift to are harmed. The mod has no hook or setting for this.
 */
@Pseudo
@Mixin(BurnerEffects.class)
abstract class TrappedSmokeMixin {
  @WrapOperation(
      method =
          "applySmokeAndHazard(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;ZZZ)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/firewood/world/BurnerEffects;applySmokeInhalationInBox(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/AABB;)V",
              // The calls before it are the plumes over a fire, a cap and a smoke hole.
              ordinal = 4))
  private static void mineheim$keepSmokeInItsRoom(
      ServerLevel level,
      AABB box,
      Operation<Void> harm,
      @Local(argsOnly = true, ordinal = 0) BlockPos burner,
      @Local VentilationHelper.SmokeFlowResult flow) {
    List<LivingEntity> near =
        level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
    if (near.isEmpty()) {
      return;
    }
    Set<BlockPos> smoke = TrappedSmoke.reach(level, box, burner, flow);
    for (LivingEntity entity : near) {
      AABB body = entity.getBoundingBox();
      if (BlockPos.betweenClosedStream(body).anyMatch(smoke::contains)) {
        harm.call(level, body);
      }
    }
  }
}
