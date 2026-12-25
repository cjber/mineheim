package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimsmithy.ItemLevel;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Two worn items ground into one keep the higher level. */
@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
  @WrapOperation(
      method = "mergeItems",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/item/ItemStack;set(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
  private Object mineheim$keepLevel(
      ItemStack result,
      DataComponentType<Integer> maxDamage,
      Object durability,
      Operation<Object> original,
      @Local(argsOnly = true, ordinal = 0) ItemStack first,
      @Local(argsOnly = true, ordinal = 1) ItemStack second) {
    ItemLevel.merge(result, first, second);
    return durability;
  }
}
