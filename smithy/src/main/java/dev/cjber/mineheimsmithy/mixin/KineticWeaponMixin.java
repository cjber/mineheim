package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimsmithy.ItemLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.KineticWeapon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A charging spear ignores the damage attribute, so its level is counted here. */
@Mixin(KineticWeapon.class)
abstract class KineticWeaponMixin {
  @WrapOperation(
      method = "damageEntities",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/LivingEntity;stabAttack(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z"))
  private boolean mineheim$addDamage(
      LivingEntity attacker,
      EquipmentSlot slot,
      Entity target,
      float damage,
      boolean dealsDamage,
      boolean dealsKnockback,
      boolean dismounts,
      Operation<Boolean> original,
      @Local(argsOnly = true) ItemStack spear) {
    return original.call(
        attacker,
        slot,
        target,
        damage * (float) ItemLevel.damageFactor(spear),
        dealsDamage,
        dealsKnockback,
        dismounts);
  }
}
