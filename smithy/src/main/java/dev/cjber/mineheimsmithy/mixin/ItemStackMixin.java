package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimsmithy.ItemLevel;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.apache.commons.lang3.function.TriConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds what the level gives to the item's own durability and attributes, in play and in its
 * tooltip.
 */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
  @ModifyReturnValue(method = "getMaxDamage", at = @At("RETURN"))
  private int mineheim$addDurability(int own) {
    return ItemLevel.durability((ItemStack) (Object) this, own);
  }

  @Inject(
      method =
          "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",
      at = @At("RETURN"))
  private void mineheim$addBonuses(
      EquipmentSlot slot,
      BiConsumer<Holder<Attribute>, AttributeModifier> consumer,
      CallbackInfo callback) {
    for (ItemAttributeModifiers.Entry bonus : ItemLevel.bonuses((ItemStack) (Object) this)) {
      if (bonus.slot().test(slot)) {
        consumer.accept(bonus.attribute(), ItemLevel.in(slot, bonus.modifier()));
      }
    }
  }

  @Inject(
      method =
          "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Lorg/apache/commons/lang3/function/TriConsumer;)V",
      at = @At("RETURN"))
  private void mineheim$showBonuses(
      EquipmentSlotGroup slot,
      TriConsumer<Holder<Attribute>, AttributeModifier, ItemAttributeModifiers.Display> consumer,
      CallbackInfo callback) {
    for (ItemAttributeModifiers.Entry bonus : ItemLevel.bonuses((ItemStack) (Object) this)) {
      if (bonus.slot() == slot) {
        consumer.accept(bonus.attribute(), bonus.modifier(), bonus.display());
      }
    }
  }
}
