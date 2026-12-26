package dev.cjber.mineheimwilds.mixin.sea;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimwilds.sea.Serpent;
import dev.cjber.mineheimwilds.sea.SerpentLevel;
import dev.cjber.mineheimwilds.sea.SerpentPart;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
  @ModifyReturnValue(method = "getEntityOrPart", at = @At("RETURN"))
  private @Nullable Entity mineheim_wilds$serpentPart(@Nullable Entity found, int id) {
    if (found == null) {
      for (Serpent serpent : ((SerpentLevel) this).mineheim_wilds$serpents()) {
        for (SerpentPart part : serpent.parts()) {
          if (part.getId() == id) {
            return part;
          }
        }
      }
    }
    return found;
  }
}
