package dev.cjber.mineheimwilds.client.journey;

import dev.cjber.mineheimwilds.journey.Offering;
import dev.cjber.mineheimwilds.journey.OfferingStone;
import dev.cjber.mineheimwilds.journey.Trophy;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Under the crosshair: what an offering stone wants, or what a trophy gives. */
final class LookLabel implements HudElement {
  private static final int BELOW_CROSSHAIR = 14;
  private static final int ICON = 18;
  private static final int WHITE = 0xFFFFFFFF;

  @Override
  public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
    Minecraft client = Minecraft.getInstance();
    if (client.level == null
        || !(client.hitResult instanceof BlockHitResult hit)
        || hit.getType() == HitResult.Type.MISS) {
      return;
    }
    BlockState state = client.level.getBlockState(hit.getBlockPos());
    int y = graphics.guiHeight() / 2 + BELOW_CROSSHAIR;
    if (state.getBlock() instanceof OfferingStone) {
      Offering offering = Offering.of(OfferingStone.boss(state));
      ItemStack icon = offering.stack();
      Component label =
          Component.translatable(
              "altar.mineheim_wilds.label", offering.count(), icon.getHoverName());
      int x = (graphics.guiWidth() - ICON - client.font.width(label)) / 2;
      graphics.fakeItem(icon, x, y - 4);
      graphics.text(client.font, label, x + ICON, y, WHITE);
    } else if (state.getBlock() instanceof Trophy trophy) {
      graphics.centeredText(
          client.font,
          Component.translatable("power.mineheim_wilds." + trophy.boss().id()),
          graphics.guiWidth() / 2,
          y,
          WHITE);
    }
  }
}
