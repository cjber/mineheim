package dev.cjber.mineheimfixes.mixin;

import net.jmb19905.niftycarts.client.NiftyCartsClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Useful Carts takes R from the Skills screen to hitch a cart. Only the default changes, so a
 * player's saved controls stay as they are.
 */
@Mixin(NiftyCartsClient.class)
abstract class CartKeysMixin {
  @ModifyArg(
      method = "onInitializeClient",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/KeyMapping;<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;)V",
              ordinal = 0),
      index = 2)
  private int mineheim$hitchKey(int key) {
    return GLFW.GLFW_KEY_H;
  }
}
