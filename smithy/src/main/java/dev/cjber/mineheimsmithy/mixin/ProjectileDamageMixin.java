package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.cjber.mineheimsmithy.ItemLevel;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An arrow hits harder from an upgraded bow, and so does an upgraded trident when thrown. */
@Mixin({AbstractArrow.class, ThrownTrident.class})
abstract class ProjectileDamageMixin {
  @ModifyExpressionValue(
      method = "onHitEntity",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDamage(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
  private float mineheim$addDamage(float damage) {
    return damage * (float) ItemLevel.damageFactor(((AbstractArrow) (Object) this).getWeaponItem());
  }
}
