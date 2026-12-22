package dev.cjber.mineheimfixes.mixin;

import com.coolerpromc.experienceskills.api.type.ExperienceType;
import com.coolerpromc.experienceskills.client.SkillText;
import com.coolerpromc.experienceskills.client.screen.SkillsScreen;
import com.coolerpromc.experienceskills.skill.SkillManager;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimfixes.MineheimFixesClient;
import dev.cjber.mineheimfixes.SkillRules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Says, inside the Skills screen, what a transfer will take and give and why a bottle cannot be
 * filled, and turns off a button that would do nothing. Experience Skills only answers in chat,
 * which the screen hides.
 */
@Mixin(SkillsScreen.class)
abstract class SkillsScreenMixin extends Screen {
  @Unique private static final int MINEHEIM$LINES = 22;
  @Unique private static final int MINEHEIM$NOTE = 0xFFFFFFFF;
  @Unique private static final int MINEHEIM$PROBLEM = 0xFFFF7777;

  @Shadow private CycleButton<ExperienceType> fromButton;
  @Shadow private CycleButton<ExperienceType> toButton;
  @Shadow private EditBox amountBox;
  @Shadow private CycleButton<ExperienceType> bottleSkill;
  @Unique private Button mineheim$transfer;
  @Unique private Button mineheim$bottle;

  private SkillsScreenMixin(Component title) {
    super(title);
  }

  /** Makes room above the footer for the two lines. */
  @ModifyReturnValue(method = "listBottom", at = @At("RETURN"))
  private int mineheim$shortenList(int bottom) {
    return bottom - MINEHEIM$LINES;
  }

  @Inject(method = "init", at = @At("TAIL"))
  private void mineheim$findButtons(CallbackInfo callback) {
    mineheim$transfer = mineheim$button("screen.experienceskills.transfer");
    mineheim$bottle = mineheim$button("screen.experienceskills.bottle");
  }

  @Unique
  private Button mineheim$button(String key) {
    Component label = Component.translatable(key);
    for (GuiEventListener child : children()) {
      if (child instanceof Button button && button.getMessage().equals(label)) {
        return button;
      }
    }
    return null;
  }

  @Inject(method = "extractRenderState", at = @At("TAIL"))
  private void mineheim$explain(
      GuiGraphicsExtractor graphics,
      int mouseX,
      int mouseY,
      float partialTick,
      CallbackInfo callback) {
    SkillRules rules = MineheimFixesClient.rules();
    LocalPlayer player = minecraft.player;
    if (rules == null || player == null) {
      return;
    }
    // The list ends MINEHEIM$LINES above the footer, which starts 74 above the bottom edge.
    int top = height - 74 - MINEHEIM$LINES;
    if (mineheim$transfer != null) {
      mineheim$transfer(graphics, rules, player, top + 2);
    }
    if (mineheim$bottle != null) {
      mineheim$bottle(graphics, rules, player, top + 12);
    }
  }

  @Unique
  private void mineheim$transfer(
      GuiGraphicsExtractor graphics, SkillRules rules, LocalPlayer player, int y) {
    ExperienceType from = fromButton.getValue();
    ExperienceType to = toButton.getValue();
    String digits = amountBox.getValue().replaceAll("[^0-9]", "");
    int amount = digits.isEmpty() ? 0 : (int) Math.min(Long.parseLong(digits), Integer.MAX_VALUE);
    int moved = Math.min(amount, SkillManager.getPoints(player, from));
    int gain = SkillRules.usable(to, SkillManager.getPoints(player, to), rules.received(moved));
    Component problem = null;
    if (!rules.transfers()) {
      problem = Component.translatable("commands.experienceskills.transfer.disabled");
    } else if (from == to) {
      problem = Component.translatable("commands.experienceskills.transfer.same");
    } else if (amount > 0 && moved == 0) {
      problem = Component.translatable("commands.experienceskills.transfer.empty");
    } else if (amount > 0 && rules.received(moved) == 0) {
      problem =
          Component.literal("Too few: " + moved + " would add nothing to " + mineheim$name(to));
    } else if (amount > 0 && gain == 0) {
      problem = Component.literal(mineheim$name(to) + " is already at its highest level");
    }
    mineheim$transfer.active = problem == null && amount > 0;
    Component line = problem;
    if (line == null) {
      line =
          Component.literal(
              amount == 0
                  ? "Transfers keep "
                      + Math.round(rules.efficiency() * 100)
                      + "% of the points, rounded down"
                  : "Transfer takes "
                      + moved
                      + " "
                      + mineheim$name(from)
                      + " and gives "
                      + gain
                      + " "
                      + mineheim$name(to));
    }
    graphics.centeredText(
        font, line, width / 2, y, problem == null ? MINEHEIM$NOTE : MINEHEIM$PROBLEM);
  }

  @Unique
  private void mineheim$bottle(
      GuiGraphicsExtractor graphics, SkillRules rules, LocalPlayer player, int y) {
    Component problem = null;
    if (!rules.bottling()) {
      problem = Component.translatable("commands.experienceskills.bottle.disabled");
    } else if (player.isSpectator()) {
      problem = Component.translatable("commands.experienceskills.bottle.unavailable");
    } else if (SkillManager.getPoints(player, bottleSkill.getValue()) < rules.bottleXp()) {
      problem = Component.translatable("commands.experienceskills.bottle.xp", rules.bottleXp());
    } else if (!player.getInventory().hasAnyMatching(stack -> stack.is(Items.GLASS_BOTTLE))) {
      problem = Component.translatable("commands.experienceskills.bottle.glass");
    }
    mineheim$bottle.active = problem == null;
    Component line =
        problem != null
            ? problem
            : Component.literal("Bottle XP takes " + rules.bottleXp() + " XP and one glass bottle");
    graphics.centeredText(
        font, line, width / 2, y, problem == null ? MINEHEIM$NOTE : MINEHEIM$PROBLEM);
  }

  @Unique
  private static String mineheim$name(ExperienceType type) {
    return SkillText.skillName(type).getString();
  }
}
