package dev.cjber.mineheimwilds.client.journey;

import dev.cjber.mineheimwilds.journey.Journey;
import dev.cjber.mineheimwilds.journey.Power;
import dev.cjber.mineheimwilds.journey.Powers;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The held power in the bottom right corner: its trophy, and its time left, its rest or its key.
 */
final class PowerHud implements HudElement {
  private static final Identifier FRAME = Identifier.withDefaultNamespace("hud/effect_background");
  private static final Identifier ACTIVE_FRAME =
      Identifier.withDefaultNamespace("hud/effect_background_ambient");
  private static final int SIZE = 24;
  private static final int MARGIN = 4;
  private static final int ACTIVE = 0xFFFFFFFF;
  private static final int RESTING = 0xFFA0A0A0;
  private static final int SHADE = 0xA0101010;

  @Override
  public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
    Minecraft client = Minecraft.getInstance();
    Player player = client.player;
    if (player == null || player.isSpectator()) {
      return;
    }
    Powers.held(player).ifPresent(power -> draw(graphics, client, player, power));
  }

  private static void draw(
      GuiGraphicsExtractor graphics, Minecraft client, Player player, Power power) {
    long now = player.level().getGameTime();
    boolean active = power.active(now);
    boolean ready = !active && power.ready(now);
    int x = graphics.guiWidth() - SIZE - MARGIN;
    int y = graphics.guiHeight() - SIZE - MARGIN;
    graphics.blitSprite(
        RenderPipelines.GUI_TEXTURED, active ? ACTIVE_FRAME : FRAME, x, y, SIZE, SIZE);
    graphics.fakeItem(new ItemStack(Journey.trophy(power.boss())), x + 4, y + 4);
    if (!active && !ready) {
      graphics.fill(x + 3, y + 3, x + SIZE - 3, y + SIZE - 3, SHADE);
    }
    Component label =
        ready
            ? JourneyClient.CALL_POWER.getTranslatedKeyMessage()
            : Component.literal(StringUtil.formatTickDuration(power.remaining(now), 20));
    graphics.text(
        client.font,
        label,
        x - MARGIN - client.font.width(label),
        y + (SIZE - client.font.lineHeight) / 2 + 1,
        active || ready ? ACTIVE : RESTING);
  }
}
