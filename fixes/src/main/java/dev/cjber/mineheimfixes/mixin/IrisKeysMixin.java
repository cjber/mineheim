package dev.cjber.mineheimfixes.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.irisshaders.iris.Iris;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Iris's defaults take O from Shippy Ships' sleep on ship and R from the Skills screen. Only the
 * defaults change, so a player's saved controls stay as they are.
 */
@Pseudo
@Mixin(Iris.class)
abstract class IrisKeysMixin {
  private static final String NEW_KEY =
      "Lnet/minecraft/client/KeyMapping;<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;)V";

  /** Reload shaders: unbound. */
  @ModifyArg(
      method = "onEarlyInitialize",
      at = @At(value = "INVOKE", target = NEW_KEY, ordinal = 0),
      index = 2)
  private int mineheim$reloadKey(int key) {
    return InputConstants.UNKNOWN.getValue();
  }

  /** Shader pack screen: J. */
  @ModifyArg(
      method = "onEarlyInitialize",
      at = @At(value = "INVOKE", target = NEW_KEY, ordinal = 2),
      index = 2)
  private int mineheim$shaderPackKey(int key) {
    return GLFW.GLFW_KEY_J;
  }
}
