package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cjber.mineheimwilds.client.StarName;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Shows a starred mob's name and stars to a player who looks at it. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
  @ModifyExpressionValue(
      method = "extractRenderState",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z"))
  private boolean mineheimWilds$showStars(boolean shown, @Local(argsOnly = true) Entity entity) {
    return shown || StarName.lookedAt(entity);
  }

  @ModifyExpressionValue(
      method = "extractRenderState",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/EntityRenderer;getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;"))
  private @Nullable Component mineheimWilds$addStars(
      @Nullable Component name, @Local(argsOnly = true) Entity entity) {
    return name == null ? null : StarName.withStars(entity, name);
  }
}
