package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.journey.Powers;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Lets no cold near a player with the Great Wolf's power, whatever other mods say of freezing. */
@Mixin(LivingEntity.class)
abstract class PowerMixin {
  @WrapMethod(method = "canFreeze")
  private boolean mineheimWilds$neverFreezes(Operation<Boolean> original) {
    return original.call() && !Powers.has((LivingEntity) (Object) this, Boss.ISGRIM);
  }
}
