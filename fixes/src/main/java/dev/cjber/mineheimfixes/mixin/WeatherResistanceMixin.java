package dev.cjber.mineheimfixes.mixin;

import com.github.thedeathlycow.thermoo.api.core.v2.source.RandomlyDodgeReduction;
import com.github.thedeathlycow.thermoo.api.entity.v1.ThermooAttributes;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Thermoo keeps the weather out by a chance from 0 to 1, but takes it from the resistance to every
 * cold, which counts in whole points. A fur coat alone was then proof against any weather, even
 * soaked. The resistance to the weather is the chance, and is what Frostiful takes from the wet. It
 * is changed here because a world keeps its own order of data packs, so one cannot be relied on to
 * override Thermoo's.
 */
@Mixin(RandomlyDodgeReduction.class)
abstract class WeatherResistanceMixin {
  @ModifyExpressionValue(
      method = "applyReduction",
      at =
          @At(
              value = "FIELD",
              target =
                  "Lcom/github/thedeathlycow/thermoo/api/core/v2/source/RandomlyDodgeReduction;coldResistanceAttribute:Lnet/minecraft/core/Holder;",
              opcode = Opcodes.GETFIELD))
  private Holder<Attribute> mineheim$resistTheWeather(Holder<Attribute> resistance) {
    return resistance.equals(ThermooAttributes.FROST_RESISTANCE)
        ? ThermooAttributes.ENVIRONMENT_FROST_RESISTANCE
        : resistance;
  }
}
