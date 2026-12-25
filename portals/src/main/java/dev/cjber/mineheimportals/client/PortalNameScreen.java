package dev.cjber.mineheimportals.client;

import dev.cjber.mineheimportals.PortalNetwork;
import dev.cjber.mineheimportals.network.SetPortalNamePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Names a portal. Enter or Done saves, Escape closes without a change. */
@Environment(EnvType.CLIENT)
public final class PortalNameScreen extends Screen {
  private static final int TITLE_COLOR = 0xFFFFFFFF;
  private static final int HINT_COLOR = 0xFFA0A0A0;

  private final BlockPos pos;
  private final String initialName;
  private EditBox nameBox;

  public PortalNameScreen(BlockPos pos, String name) {
    super(Component.translatable("screen.mineheim_portals.title"));
    this.pos = pos;
    this.initialName = name;
  }

  @Override
  protected void init() {
    int boxY = this.height / 2 - 20;
    this.nameBox =
        new EditBox(
            this.font,
            this.width / 2 - 100,
            boxY,
            200,
            20,
            Component.translatable("screen.mineheim_portals.title"));
    this.nameBox.setMaxLength(PortalNetwork.MAX_NAME_LENGTH);
    this.nameBox.setValue(this.initialName);
    this.addRenderableWidget(this.nameBox);
    this.addRenderableWidget(
        Button.builder(CommonComponents.GUI_DONE, button -> this.save())
            .bounds(this.width / 2 - 100, boxY + 56, 200, 20)
            .build());
    this.setInitialFocus(this.nameBox);
  }

  @Override
  public boolean keyPressed(KeyEvent event) {
    if (event.isConfirmation()) {
      this.save();
      return true;
    }
    return super.keyPressed(event);
  }

  private void save() {
    if (this.nameBox == null) {
      return;
    }
    ClientPlayNetworking.send(new SetPortalNamePayload(this.pos, this.nameBox.getValue()));
    this.minecraft.setScreen(null);
  }

  @Override
  public void extractRenderState(
      GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    int centerX = this.width / 2;
    int boxY = this.height / 2 - 20;
    graphics.centeredText(this.font, this.title, centerX, boxY - 32, TITLE_COLOR);
    graphics.centeredText(
        this.font,
        Component.translatable("screen.mineheim_portals.hint"),
        centerX,
        boxY + 28,
        HINT_COLOR);
  }

  @Override
  public void removed() {
    this.minecraft.textInputManager().stopTextInput();
    super.removed();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public boolean isInGameUi() {
    return true;
  }
}
