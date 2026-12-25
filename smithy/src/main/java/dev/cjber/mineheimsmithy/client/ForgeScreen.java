package dev.cjber.mineheimsmithy.client;

import dev.cjber.mineheimsmithy.ForgeMenu;
import dev.cjber.mineheimsmithy.ItemLevel;
import dev.cjber.mineheimsmithy.MineheimSmithy;
import dev.cjber.mineheimsmithy.UpgradeCost;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Shows what repair and the next level give and cost, and asks the server for them. */
final class ForgeScreen extends AbstractContainerScreen<ForgeMenu> {
  private static final Identifier BACKGROUND =
      Identifier.fromNamespaceAndPath(MineheimSmithy.MOD_ID, "textures/gui/container/forge.png");
  private static final int HEIGHT = ForgeMenu.INVENTORY_Y + 82;
  private static final int TEXT_X = 44;
  private static final int TEXT_WIDTH = 124;
  private static final int COST_Y = 60;
  private static final int COST_WIDTH = 62;
  private static final int BUTTON_Y = 78;
  private static final int TEXT = 0xFF404040;
  private static final int BETTER = 0xFF1E6B1E;
  private static final int MISSING = 0xFFA82020;

  /** One thing to pay: what counts for it, how many, and where it is drawn. */
  private record Price(HolderSet<Item> items, int count, int x) {
    /** Turns through the items when more than one kind will do. */
    ItemStack icon() {
      return new ItemStack(items.get((int) (Util.getMillis() / 1000 % items.size())));
    }
  }

  private Button repair;
  private Button upgrade;

  ForgeScreen(ForgeMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title, 176, HEIGHT);
  }

  @Override
  protected void init() {
    super.init();
    repair =
        addRenderableWidget(
            Button.builder(text("repair"), button -> ask(ForgeMenu.REPAIR))
                .bounds(leftPos + 7, topPos + BUTTON_Y, 78, 20)
                .build());
    upgrade =
        addRenderableWidget(
            Button.builder(text("upgrade"), button -> ask(ItemLevel.of(menu.workpiece()) + 1))
                .bounds(leftPos + 91, topPos + BUTTON_Y, 78, 20)
                .build());
    containerTick();
  }

  private void ask(int button) {
    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
  }

  @Override
  protected void containerTick() {
    ItemStack stack = menu.workpiece();
    repair.active = stack.isDamaged();
    upgrade.active = next().map(cost -> cost.canPay(minecraft.player.getInventory())).orElse(false);
  }

  private Optional<UpgradeCost> next() {
    ItemStack stack = menu.workpiece();
    return stack.isEmpty() ? Optional.empty() : UpgradeCost.next(stack);
  }

  @Override
  public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
    super.extractBackground(graphics, mouseX, mouseY, a);
    graphics.blit(
        RenderPipelines.GUI_TEXTURED,
        BACKGROUND,
        leftPos,
        topPos,
        0,
        0,
        imageWidth,
        imageHeight,
        256,
        256);
  }

  @Override
  protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
    super.extractLabels(graphics, mouseX, mouseY);
    ItemStack stack = menu.workpiece();
    if (stack.isEmpty()) {
      graphics.textWithWordWrap(font, text("empty"), TEXT_X, 22, TEXT_WIDTH, TEXT, false);
      return;
    }
    int level = ItemLevel.of(stack);
    List<Price> prices = prices();
    ItemStack better = prices.isEmpty() ? stack : ItemLevel.set(stack.copy(), level + 1);
    int y = 19;
    line(graphics, "level", y, stack, better, item -> String.valueOf(ItemLevel.of(item)));
    y += 11;
    line(graphics, "durability", y, stack, better, item -> String.valueOf(item.getMaxDamage()));
    for (Stat stat : stats(stack)) {
      y += 11;
      line(graphics, stat.name(), y, stack, better, stat.value());
    }
    for (Price price : prices) {
      graphics.item(price.icon(), price.x(), COST_Y);
      int held = UpgradeCost.held(minecraft.player.getInventory(), price.items());
      boolean enough = held >= price.count() || minecraft.player.hasInfiniteMaterials();
      graphics.text(
          font,
          text("have", held, price.count()),
          price.x() + 19,
          COST_Y + 5,
          enough ? TEXT : MISSING,
          false);
    }
    if (prices.isEmpty()) {
      String reason = level == ItemLevel.MAX ? "full" : "repair_only";
      graphics.text(font, text(reason), TEXT_X, COST_Y + 5, TEXT, false);
    }
  }

  private void line(
      GuiGraphicsExtractor graphics,
      String name,
      int y,
      ItemStack now,
      ItemStack next,
      Function<ItemStack, String> value) {
    Component before = text(name, value.apply(now));
    graphics.text(font, before, TEXT_X, y, TEXT, false);
    if (now != next) {
      graphics.text(
          font,
          Component.literal("> " + value.apply(next)),
          TEXT_X + font.width(before) + 4,
          y,
          BETTER,
          false);
    }
  }

  private record Stat(String name, Function<ItemStack, String> value) {}

  /** The lines under durability, at most two: a trident's hit and throw. */
  private List<Stat> stats(ItemStack stack) {
    List<Stat> stats = new ArrayList<>();
    double fist = minecraft.player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
    if (ItemLevel.value(stack, Attributes.ATTACK_DAMAGE, 0) > 0) {
      stats.add(
          new Stat(
              "damage", item -> number(ItemLevel.value(item, Attributes.ATTACK_DAMAGE, fist))));
    }
    if (ItemLevel.shoots(stack)) {
      stats.add(new Stat("shot", ForgeScreen::shot));
    }
    if (stats.isEmpty() && ItemLevel.canGrow(stack)) {
      stats.add(new Stat("armour", item -> number(ItemLevel.value(item, Attributes.ARMOR, 0))));
    }
    return stats;
  }

  private static String number(double value) {
    return ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(value);
  }

  static String shot(ItemStack stack) {
    return Math.round((ItemLevel.damageFactor(stack) - 1) * 100) + "%";
  }

  private List<Price> prices() {
    return next()
        .map(cost -> {
          List<Price> prices = new ArrayList<>();
          prices.add(new Price(cost.material(), cost.count(), TEXT_X));
          if (cost.master().size() > 0) {
            prices.add(new Price(cost.master(), 1, TEXT_X + COST_WIDTH));
          }
          return prices;
        })
        .orElse(List.of());
  }

  @Override
  protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
    super.extractTooltip(graphics, mouseX, mouseY);
    for (Price price : prices()) {
      if (isHovering(price.x(), COST_Y, COST_WIDTH, 16, mouseX, mouseY)) {
        graphics.setTooltipForNextFrame(font, price.icon(), mouseX, mouseY);
      }
    }
  }

  private static Component text(String key, Object... args) {
    return Component.translatable("container.mineheim_smithy.forge." + key, args);
  }
}
