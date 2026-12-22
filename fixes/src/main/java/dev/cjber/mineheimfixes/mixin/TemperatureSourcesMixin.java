package dev.cjber.mineheimfixes.mixin;

import com.github.thedeathlycow.thermoo.api.core.v2.TemperatureChange;
import com.github.thedeathlycow.thermoo.api.core.v2.registry.ThermooRegistries;
import com.github.thedeathlycow.thermoo.impl.core.BuiltinTemperatureSourcesImpl;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Thermoo looks its temperature sources up in every level it sees. Polymer's stand-in world, which
 * it builds to draw graves, has no data registries, so the lookup threw and the world failed to
 * build. A world without the registry never changes a temperature, so it gets no sources. Neither
 * mod offers a hook for this.
 */
@Mixin(BuiltinTemperatureSourcesImpl.class)
abstract class TemperatureSourcesMixin {
  @Inject(
      method =
          "create(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/resources/ResourceKey;)Lcom/github/thedeathlycow/thermoo/api/core/v2/TemperatureChange;",
      at = @At("HEAD"),
      cancellable = true)
  private static void mineheim$skipWithoutRegistry(
      RegistryAccess access,
      ResourceKey<?> source,
      CallbackInfoReturnable<TemperatureChange> callback) {
    if (access.lookup(ThermooRegistries.TEMPERATURE_SOURCE).isEmpty()) {
      callback.setReturnValue(null);
    }
  }
}
