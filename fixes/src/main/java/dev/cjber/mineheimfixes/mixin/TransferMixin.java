package dev.cjber.mineheimfixes.mixin;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.command.custom.ExperienceSkillsCommand;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A transfer that would round down to nothing is refused before the source loses its points. */
@Mixin(ExperienceSkillsCommand.class)
abstract class TransferMixin {
  @Inject(
      method = "transferExperience",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/coolerpromc/experienceskills/skill/SkillManager;setPoints(Lnet/minecraft/server/level/ServerPlayer;Lcom/coolerpromc/experienceskills/api/type/ExperienceType;IZ)V"))
  private static void mineheim$refuseEmptyTransfer(
      CommandSourceStack source,
      ExperienceType from,
      ExperienceType to,
      int points,
      CallbackInfoReturnable<Integer> callback,
      // The command's locals after its arguments: the player's points, those moved, those received.
      @Local(ordinal = 3) int received)
      throws CommandSyntaxException {
    if (received <= 0) {
      throw new SimpleCommandExceptionType(
              Component.translatableWithFallback(
                  "commands.mineheim_fixes.transfer.nothing",
                  "Nothing moved: too few points to add any to the other skill"))
          .create();
    }
  }
}
