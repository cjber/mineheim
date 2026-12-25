package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.boss.BossMinion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.animal.wolf.WolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.resources.Identifier;

/** Isgrim's pack: the game's own snowy wolves, angry. */
@Environment(EnvType.CLIENT)
final class WinterWolfRenderer extends MobRenderer<BossMinion, WolfRenderState, WolfModel> {
  private static final Identifier TEXTURE =
      Identifier.withDefaultNamespace("textures/entity/wolf/wolf_snowy_angry.png");
  private static final float ANGRY_TAIL = 1.54F;

  WinterWolfRenderer(EntityRendererProvider.Context context) {
    super(context, new AdultWolfModel(context.bakeLayer(ModelLayers.WOLF)), 0.5F);
  }

  @Override
  public WolfRenderState createRenderState() {
    WolfRenderState state = new WolfRenderState();
    state.isAngry = true;
    state.tailAngle = ANGRY_TAIL;
    return state;
  }

  @Override
  public Identifier getTextureLocation(WolfRenderState state) {
    return TEXTURE;
  }
}
