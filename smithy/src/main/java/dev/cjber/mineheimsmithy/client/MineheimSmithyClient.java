package dev.cjber.mineheimsmithy.client;

import dev.cjber.mineheimsmithy.ItemLevel;
import dev.cjber.mineheimsmithy.MineheimSmithy;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;

/** Registers the forge's screen and the level line in tooltips. */
public final class MineheimSmithyClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    MenuScreens.register(MineheimSmithy.FORGE_MENU, ForgeScreen::new);
    ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
      int level = ItemLevel.of(stack);
      if (level == 1) {
        return;
      }
      lines.add(
          1,
          Component.translatable("tooltip.mineheim_smithy.level", level)
              .withStyle(ChatFormatting.GOLD));
      if (ItemLevel.shoots(stack)) {
        lines.add(
            2,
            Component.translatable("tooltip.mineheim_smithy.shot", ForgeScreen.shot(stack))
                .withStyle(ChatFormatting.BLUE));
      }
    });
  }
}
