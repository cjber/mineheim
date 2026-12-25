package dev.cjber.mineheimwilds.mixin;

import dev.cjber.mineheimwilds.raid.RaidMobs;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Illagers forget how to get through doors outside a village raid. Ours keep trying. */
@Mixin(PathNavigation.class)
abstract class PathNavigationMixin {
  @Shadow @Final protected Mob mob;

  @ModifyVariable(method = "setCanOpenDoors", at = @At("HEAD"), argsOnly = true)
  private boolean mineheimWilds$raidersSeekDoors(boolean canOpenDoors) {
    return canOpenDoors || RaidMobs.is(mob);
  }
}
