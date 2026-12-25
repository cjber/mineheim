package dev.cjber.mineheimwilds.mixin.sea;

import dev.cjber.mineheimwilds.sea.SerpentPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Player.class)
abstract class PlayerAttackMixin {
  /** A blow to the body counts in full: enchantments, weapon wear and all. */
  @ModifyVariable(method = "attack", at = @At("HEAD"), argsOnly = true)
  private Entity mineheim_wilds$strikeWholeSerpent(Entity target) {
    return target instanceof SerpentPart part ? part.serpent() : target;
  }
}
