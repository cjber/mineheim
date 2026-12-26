package dev.cjber.mineheimwilds.client;

import dev.cjber.mineheimwilds.Danger;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The name of a starred mob, with its stars, while the player looks at the mob. */
public final class StarName {
  /** Far enough to see the stars before the mob is close, near enough to aim at it. */
  private static final double RANGE = 24;

  private StarName() {}

  public static boolean lookedAt(Entity entity) {
    Danger danger = Danger.of(entity);
    Minecraft minecraft = Minecraft.getInstance();
    Entity viewer = minecraft.getCameraEntity();
    if (danger == null
        || danger.stars() == 0
        || viewer == null
        || minecraft.player == null
        || !Minecraft.renderNames()
        || entity.isInvisibleTo(minecraft.player)) {
      return false;
    }
    Vec3 eye = viewer.getEyePosition();
    Vec3 end = eye.add(viewer.getViewVector(1).scale(RANGE));
    return entity
        .getBoundingBox()
        .clip(eye, end)
        .filter(hit ->
            viewer
                    .level()
                    .clip(
                        new ClipContext(
                            eye, hit, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer))
                    .getType()
                == HitResult.Type.MISS)
        .isPresent();
  }

  /** The name with the mob's stars after it, or the name alone for a mob without stars. */
  public static Component withStars(Entity entity, Component name) {
    Danger danger = Danger.of(entity);
    if (danger == null || danger.stars() == 0) {
      return name;
    }
    return Component.empty()
        .append(name)
        .append(Component.literal(" " + "★".repeat(danger.stars())).withStyle(ChatFormatting.GOLD));
  }
}
