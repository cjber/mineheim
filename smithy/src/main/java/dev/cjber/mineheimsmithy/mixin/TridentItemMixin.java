package dev.cjber.mineheimsmithy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cjber.mineheimsmithy.ItemLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A riptide dash ignores the damage attribute, so the trident's level is counted here. */
@Mixin(TridentItem.class)
abstract class TridentItemMixin {
  @WrapOperation(
      method = "releaseUsing",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;startAutoSpinAttack(IFLnet/minecraft/world/item/ItemStack;)V"))
  private void mineheim$addDamage(
      Player player, int ticks, float damage, ItemStack trident, Operation<Void> original) {
    original.call(player, ticks, damage * (float) ItemLevel.damageFactor(trident), trident);
  }
}
