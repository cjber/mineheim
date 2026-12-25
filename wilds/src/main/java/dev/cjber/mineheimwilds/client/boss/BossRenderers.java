package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.boss.BossMob;
import dev.cjber.mineheimwilds.boss.Bosses;
import java.util.function.Function;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.world.entity.EntityType;

/** The models and renderers of the bosses, their helpers and their spells. */
@Environment(EnvType.CLIENT)
public final class BossRenderers {
  static final ModelLayerLocation SAPLING = layer("sapling");
  static final ModelLayerLocation ROOT = layer("root");
  static final ModelLayerLocation LUMP = layer("lump");

  private BossRenderers() {}

  public static void register() {
    boss(Bosses.SKOVHORN, Boss.SKOVHORN, SkovhornModel::createLayer, SkovhornModel::new, 0.9F);
    boss(Bosses.ROTVID, Boss.ROTVID, RotvidModel::createLayer, RotvidModel::new, 1.1F);
    boss(Bosses.MOSEKONG, Boss.MOSEKONG, MosekongModel::createLayer, MosekongModel::new, 1.3F);
    boss(Bosses.ISGRIM, Boss.ISGRIM, IsgrimModel::createLayer, IsgrimModel::new, 0.9F);
    boss(Bosses.SOLBRAND, Boss.SOLBRAND, SolbrandModel::createLayer, SolbrandModel::new, 1.1F);

    ModelLayerRegistry.registerModelLayer(SAPLING, SaplingModel::createLayer);
    ModelLayerRegistry.registerModelLayer(ROOT, RootModel::createLayer);
    ModelLayerRegistry.registerModelLayer(LUMP, LumpModel::createLayer);
    EntityRenderers.register(Bosses.SAPLING, SaplingRenderer::new);
    EntityRenderers.register(Bosses.WINTER_WOLF, WinterWolfRenderer::new);
    EntityRenderers.register(Bosses.SPELL, SpellRenderer::new);
  }

  private static <T extends BossMob> void boss(
      EntityType<T> type,
      Boss boss,
      ModelLayerRegistry.TexturedLayerDefinitionProvider definition,
      Function<ModelPart, BossModel> model,
      float shadow) {
    ModelLayerLocation layer = layer(boss.id());
    ModelLayerRegistry.registerModelLayer(layer, definition);
    EntityRenderers.register(
        type, context -> new BossRenderer<>(context, boss, layer, model, shadow));
  }

  private static ModelLayerLocation layer(String name) {
    return new ModelLayerLocation(MineheimWilds.id(name), "main");
  }
}
