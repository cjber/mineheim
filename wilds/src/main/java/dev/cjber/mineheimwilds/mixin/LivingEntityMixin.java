package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cjber.mineheimwilds.Danger;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Hits from dangerous mobs on anything but a player, and the extra drops of starred mobs. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
  @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
  private float mineheimWilds$scaleDamage(float amount, ServerLevel level, DamageSource source) {
    // PlayerMixin has already scaled a hit on a player.
    return (Object) this instanceof Player ? amount : Danger.scaleDamage(source, amount);
  }

  // Around the inner call, since a mob forgets a loot table of its own after the outer one.
  @WrapOperation(
      method =
          "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/LivingEntity;dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;ZLnet/minecraft/resources/ResourceKey;)V"))
  private void mineheimWilds$dropMore(
      LivingEntity mob,
      ServerLevel level,
      DamageSource source,
      boolean playerKilled,
      ResourceKey<LootTable> lootTable,
      Operation<Void> original) {
    Danger danger = Danger.of(mob);
    int drops = danger == null ? 1 : danger.drops();
    for (int i = 0; i < drops; i++) {
      original.call(mob, level, source, playerKilled, lootTable);
    }
  }
}
