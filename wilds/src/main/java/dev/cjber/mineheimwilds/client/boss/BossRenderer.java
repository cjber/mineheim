package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.boss.BossMob;
import java.util.function.Function;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Draws a boss, and once more what glows on it. */
@Environment(EnvType.CLIENT)
final class BossRenderer<T extends BossMob> extends MobRenderer<T, BossRenderState, BossModel> {
  /** Antlers, crowns and swords reach far out of the box that is hit. */
  private static final double REACH = 4;

  private final Identifier texture;

  BossRenderer(
      EntityRendererProvider.Context context,
      Boss boss,
      ModelLayerLocation layer,
      Function<ModelPart, BossModel> model,
      float shadow) {
    super(context, model.apply(context.bakeLayer(layer)), shadow);
    texture = MineheimWilds.id("textures/entity/boss/" + boss.id() + ".png");
    Identifier glow = MineheimWilds.id("textures/entity/boss/" + boss.id() + "_glow.png");
    addLayer(
        new LivingEntityEmissiveLayer<>(
            this,
            state -> glow,
            (state, age) -> glow(state),
            model.apply(context.bakeLayer(layer)),
            RenderTypes::entityTranslucentEmissive,
            false));
  }

  /** The light beats slowly, and goes out as the boss falls. */
  private static float glow(BossRenderState state) {
    float beat = 0.88F + 0.12F * Mth.cos(state.ageInTicks * 0.12F);
    return beat * Mth.clamp(1 - state.deathTime / BossMob.DYING_TICKS, 0, 1);
  }

  @Override
  public BossRenderState createRenderState() {
    return new BossRenderState();
  }

  @Override
  public void extractRenderState(T boss, BossRenderState state, float partialTicks) {
    super.extractRenderState(boss, state, partialTicks);
    state.moveAnimation.copyFrom(boss.moveAnimation);
    state.move = boss.move();
    state.pace = boss.pace();
    state.hasRedOverlay = boss.hurtTime > 0;
  }

  @Override
  public Identifier getTextureLocation(BossRenderState state) {
    return texture;
  }

  /** The model has its own way to fall. */
  @Override
  protected float getFlipDegrees() {
    return 0;
  }

  @Override
  protected AABB getBoundingBoxForCulling(T boss) {
    return super.getBoundingBoxForCulling(boss).inflate(REACH);
  }
}
