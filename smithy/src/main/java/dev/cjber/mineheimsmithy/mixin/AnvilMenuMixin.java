package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.cjber.mineheimsmithy.ItemLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Two worn items combined into one keep the higher level. */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin extends ItemCombinerMenu {
  private AnvilMenuMixin(
      MenuType<?> type,
      int containerId,
      Inventory inventory,
      ContainerLevelAccess access,
      ItemCombinerMenuSlotDefinition slots) {
    super(type, containerId, inventory, access, slots);
  }

  @ModifyExpressionValue(
      method = "createResult",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;",
              ordinal = 0))
  private ItemStack mineheim$keepLevel(ItemStack result) {
    ItemStack addition = inputSlots.getItem(1);
    if (result.isDamageableItem() && addition.is(result.getItem())) {
      int usesLeft = result.getMaxDamage() - result.getDamageValue();
      ItemLevel.keepHigher(result, result, addition);
      result.setDamageValue(result.getMaxDamage() - usesLeft);
    }
    return result;
  }
}
