package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.boss.BossMinion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
final class SaplingRenderer extends MobRenderer<BossMinion, LivingEntityRenderState, SaplingModel> {
  private static final Identifier TEXTURE = MineheimWilds.id("textures/entity/boss/sapling.png");
  private static final RenderType EYES =
      RenderTypes.eyes(MineheimWilds.id("textures/entity/boss/sapling_glow.png"));

  SaplingRenderer(EntityRendererProvider.Context context) {
    super(context, new SaplingModel(context.bakeLayer(BossRenderers.SAPLING)), 0.4F);
    addLayer(
        new EyesLayer<>(this) {
          @Override
          public RenderType renderType() {
            return EYES;
          }
        });
  }

  @Override
  public LivingEntityRenderState createRenderState() {
    return new LivingEntityRenderState();
  }

  @Override
  public Identifier getTextureLocation(LivingEntityRenderState state) {
    return TEXTURE;
  }
}
