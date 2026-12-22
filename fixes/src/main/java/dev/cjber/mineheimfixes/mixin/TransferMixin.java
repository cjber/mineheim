package dev.cjber.mineheimfixes.mixin;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.command.custom.ExperienceSkillsCommand;
import com.coolerpromc.experienceskills.skill.SkillManager;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.cjber.mineheimfixes.SkillRules;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A transfer that would add nothing is refused before the source loses its points. */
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
      throw mineheim$refusal(
          "nothing", "Nothing moved: too few points to add any to the other skill");
    }
    int held = SkillManager.getPoints(source.getPlayerOrException(), to);
    if (SkillRules.usable(to, held, received) == 0) {
      throw mineheim$refusal("full", "Nothing moved: the other skill is at its highest level");
    }
  }

  @Unique
  private static CommandSyntaxException mineheim$refusal(String key, String fallback) {
    return new SimpleCommandExceptionType(
            Component.translatableWithFallback("commands.mineheim_fixes.transfer." + key, fallback))
        .create();
  }
}
