package dev.cjber.mineheimwilds.client.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.boss.Ground;
import dev.cjber.mineheimwilds.boss.Spell;
import dev.cjber.mineheimwilds.client.boss.SpellRenderState.Patch;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Draws what a boss calls up: the mark on the ground first, then the strike and what it leaves. */
@Environment(EnvType.CLIENT)
final class SpellRenderer extends EntityRenderer<Spell, SpellRenderState> {
  private static final RenderType BOLT_MARK = glowing("bolt_mark");
  private static final RenderType ROOT_MARK = lit("root_mark");
  private static final RenderType EMBER_MARK = glowing("ember_mark");
  private static final RenderType FLAME_MARK = glowing("flame_mark");
  private static final RenderType BOG_MARK = lit("bog_mark");
  private static final RenderType SCORCH = lit("scorch");
  private static final RenderType BOG_POOL = lit("bog_pool");
  private static final Identifier ROOT = MineheimWilds.id("textures/entity/boss/root.png");
  private static final Identifier EMBER = MineheimWilds.id("textures/entity/boss/ember.png");
  private static final Identifier BOG = MineheimWilds.id("textures/entity/boss/bog.png");

  private static final int WHITE = 0xF0FAFF;
  private static final int SPARK = 0xB0E8FF;
  private static final int FLAMES = 5;
  private static final int RING_POINTS = 48;
  private static final int BOLT_TICKS = 7;
  private static final int BOLT_STEPS = 7;

  /** A mark does not follow the ground further up or down than this. */
  private static final double STEEP = 2.2;

  private final RootModel root;
  private final LumpModel lump;
  private final SpriteGetter sprites;

  SpellRenderer(EntityRendererProvider.Context context) {
    super(context);
    root = new RootModel(context.bakeLayer(BossRenderers.ROOT));
    lump = new LumpModel(context.bakeLayer(BossRenderers.LUMP));
    sprites = context.getSprites();
  }

  private static RenderType lit(String name) {
    return RenderTypes.entityTranslucent(texture(name));
  }

  private static RenderType glowing(String name) {
    return RenderTypes.entityTranslucentEmissive(texture(name));
  }

  private static Identifier texture(String name) {
    return MineheimWilds.id("textures/entity/spell/" + name + ".png");
  }

  @Override
  public SpellRenderState createRenderState() {
    return new SpellRenderState();
  }

  /** The bolt, the lump and the ring all reach far out of the box. */
  @Override
  protected boolean affectedByCulling(Spell spell) {
    return false;
  }

  @Override
  public void extractRenderState(Spell spell, SpellRenderState state, float partialTicks) {
    super.extractRenderState(spell, state, partialTicks);
    state.kind = spell.kind();
    state.seed = spell.getId();
    state.turn = spell.getYRot();
    state.lump = spell.lump(state.ageInTicks);
    state.patches.clear();
    state.points.clear();
    if (state.kind == Spell.Kind.RING) {
      double radius = state.kind.grown(state.ageInTicks);
      for (int i = 0; i <= RING_POINTS; i++) {
        double angle = Math.PI * 2 * i / RING_POINTS;
        state.points.add(onGround(spell, Math.cos(angle) * radius, Math.sin(angle) * radius));
      }
      return;
    }
    lay(spell, state.patches);
    if (state.kind == Spell.Kind.EMBER || state.kind == Spell.Kind.FLAME) {
      RandomSource random = RandomSource.create(state.seed);
      for (int i = 0; i < FLAMES; i++) {
        double angle = Math.PI * 2 * (i + random.nextDouble() * 0.6) / (FLAMES - 1);
        double distance = i == 0 ? 0 : state.kind.radius() * 0.65;
        state.points.add(onGround(spell, Math.cos(angle) * distance, Math.sin(angle) * distance));
      }
    }
  }

  /** Cuts the square around the spell along the blocks, and lays each piece on its block. */
  private static void lay(Spell spell, List<Patch> patches) {
    int half = Mth.ceil(spell.kind().radius());
    double x = spell.getX();
    double z = spell.getZ();
    for (int blockX = Mth.floor(x - half); blockX < x + half; blockX++) {
      for (int blockZ = Mth.floor(z - half); blockZ < z + half; blockZ++) {
        float y = (float) onGround(spell, blockX + 0.5 - x, blockZ + 0.5 - z).y;
        if (Math.abs(y) < STEEP) {
          patches.add(
              new Patch(
                  (float) Math.max(blockX - x, -half),
                  (float) Math.max(blockZ - z, -half),
                  (float) Math.min(blockX + 1 - x, half),
                  (float) Math.min(blockZ + 1 - z, half),
                  y));
        }
      }
    }
  }

  private static Vec3 onGround(Spell spell, double x, double z) {
    double y = Ground.below(spell.level(), spell.getX() + x, spell.getY(), spell.getZ() + z);
    return new Vec3(x, y - spell.getY(), z);
  }

  @Override
  public void submit(
      SpellRenderState state,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      CameraRenderState camera) {
    float age = state.ageInTicks - state.kind.delay();
    switch (state.kind) {
      case BOLT -> {
        if (age < 0) {
          mark(state, poseStack, collector, BOLT_MARK);
        } else if (age < BOLT_TICKS) {
          bolt(state, poseStack, collector, 1 - age / BOLT_TICKS);
        }
      }
      case ROOT -> {
        if (age < 0) {
          mark(state, poseStack, collector, ROOT_MARK);
        } else {
          roots(state, poseStack, collector, age);
        }
      }
      case EMBER, FLAME -> {
        if (age < 0) {
          boolean thrown = state.kind == Spell.Kind.EMBER;
          mark(state, poseStack, collector, thrown ? EMBER_MARK : FLAME_MARK);
          if (thrown) {
            lump(state, poseStack, collector, EMBER, LightCoordsUtil.FULL_BRIGHT);
          }
        } else {
          float left = Mth.clamp((state.kind.linger() - age) / 10, 0, 1);
          decal(state, poseStack, collector, SCORCH, left);
          flames(state, poseStack, collector, left * (1 + Math.max(0, 1 - age / 6)));
        }
      }
      case BOG -> {
        if (age < 0) {
          mark(state, poseStack, collector, BOG_MARK);
          lump(state, poseStack, collector, BOG, state.lightCoords);
        } else {
          float left = Mth.clamp((state.kind.linger() - age) / 20, 0, 1);
          decal(state, poseStack, collector, BOG_POOL, left);
        }
      }
      case RING -> ring(state, poseStack, collector);
    }
    super.submit(state, poseStack, collector, camera);
  }

  /** The mark of a strike to come beats faster and brighter towards the strike. */
  private static void mark(
      SpellRenderState state, PoseStack poseStack, SubmitNodeCollector collector, RenderType type) {
    float way = state.ageInTicks / state.kind.delay();
    float beat = Mth.sin(way * way * Mth.PI * 6) * 0.15F;
    decal(
        state, poseStack, collector, type, Mth.clamp(way * 4, 0, 1) * (0.65F + way * 0.2F + beat));
  }

  private static void decal(
      SpellRenderState state,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      RenderType type,
      float alpha) {
    float half = Mth.ceil(state.kind.radius());
    // Marks that overlap lie at their own heights, or they would flicker.
    float lift = 0.02F + (state.seed & 7) * 0.003F;
    int color = ARGB.white(alpha);
    int light = state.lightCoords;
    collector.submitCustomGeometry(
        poseStack,
        type,
        (pose, buffer) -> {
          for (Patch patch : state.patches) {
            float y = patch.y() + lift;
            float left = patch.minX() / half / 2 + 0.5F;
            float right = patch.maxX() / half / 2 + 0.5F;
            float top = patch.minZ() / half / 2 + 0.5F;
            float bottom = patch.maxZ() / half / 2 + 0.5F;
            vertex(buffer, pose, patch.minX(), y, patch.minZ(), left, top, color, light);
            vertex(buffer, pose, patch.minX(), y, patch.maxZ(), left, bottom, color, light);
            vertex(buffer, pose, patch.maxX(), y, patch.maxZ(), right, bottom, color, light);
            vertex(buffer, pose, patch.maxX(), y, patch.minZ(), right, top, color, light);
          }
        });
  }

  private void flames(
      SpellRenderState state, PoseStack poseStack, SubmitNodeCollector collector, float size) {
    TextureAtlasSprite one = sprites.get(ModelBakery.FIRE_0);
    TextureAtlasSprite other = sprites.get(ModelBakery.FIRE_1);
    collector.submitCustomGeometry(
        poseStack,
        RenderTypes.entityCutout(one.atlasLocation()),
        (pose, buffer) -> {
          for (int i = 0; i < state.points.size(); i++) {
            Vec3 at = state.points.get(i);
            if (Math.abs(at.y) >= STEEP) {
              continue;
            }
            TextureAtlasSprite fire = i % 2 == 0 ? one : other;
            float height = size * (i == 0 ? 1.2F : 0.9F);
            // As it dies down it draws in too, or it would end as a cross on the ground.
            float half = 0.45F * Math.min(1, size);
            flame(buffer, pose, at, half, half, height, fire);
            flame(buffer, pose, at, half, -half, height, fire);
          }
        });
  }

  private static void flame(
      VertexConsumer buffer,
      PoseStack.Pose pose,
      Vec3 at,
      float x,
      float z,
      float height,
      TextureAtlasSprite fire) {
    float midX = (float) at.x;
    float midZ = (float) at.z;
    float y = (float) at.y;
    float left = fire.getU0();
    float right = fire.getU1();
    float top = fire.getV0();
    float bottom = fire.getV1();
    int light = LightCoordsUtil.FULL_BRIGHT;
    vertex(buffer, pose, midX - x, y, midZ - z, left, bottom, -1, light);
    vertex(buffer, pose, midX + x, y, midZ + z, right, bottom, -1, light);
    vertex(buffer, pose, midX + x, y + height, midZ + z, right, top, -1, light);
    vertex(buffer, pose, midX - x, y + height, midZ - z, left, top, -1, light);
  }

  private static void vertex(
      VertexConsumer buffer,
      PoseStack.Pose pose,
      float x,
      float y,
      float z,
      float u,
      float v,
      int color,
      int light) {
    buffer
        .addVertex(pose, x, y, z)
        .setColor(color)
        .setUv(u, v)
        .setOverlay(OverlayTexture.NO_OVERLAY)
        .setLight(light)
        .setNormal(pose, 0, 1, 0);
  }

  /** One great root and two small ones shoot up, stand a moment and sink again. */
  private void roots(
      SpellRenderState state, PoseStack poseStack, SubmitNodeCollector collector, float age) {
    float out = Math.min(Math.min((age + 1) / 2, 1), (state.kind.linger() - age) / 8);
    for (int i = 0; i < 3; i++) {
      float scale = i == 0 ? 1.3F : 0.7F;
      poseStack.pushPose();
      poseStack.mulPose(Axis.YP.rotationDegrees(state.turn + i * 150));
      poseStack.translate(i == 0 ? 0 : 0.8F, (out - 1) * 2 * scale, 0);
      poseStack.scale(-scale, -scale, scale);
      poseStack.translate(0, -1.501F, 0);
      collector.submitModel(
          root,
          state,
          poseStack,
          ROOT,
          state.lightCoords,
          OverlayTexture.NO_OVERLAY,
          state.outlineColor,
          null);
      poseStack.popPose();
    }
  }

  private void lump(
      SpellRenderState state,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      Identifier texture,
      int light) {
    poseStack.pushPose();
    poseStack.translate(state.lump.x, state.lump.y, state.lump.z);
    poseStack.mulPose(Axis.YP.rotationDegrees(state.turn));
    poseStack.mulPose(Axis.XP.rotationDegrees(state.ageInTicks * 14));
    collector.submitModel(
        lump,
        state,
        poseStack,
        texture,
        light,
        OverlayTexture.NO_OVERLAY,
        state.outlineColor,
        null);
    poseStack.popPose();
  }

  private static void bolt(
      SpellRenderState state, PoseStack poseStack, SubmitNodeCollector collector, float strength) {
    // It jumps to a new path every other tick, like the game's own lightning.
    RandomSource random = RandomSource.create(state.seed * 31L + (int) state.ageInTicks / 2);
    float[] x = new float[BOLT_STEPS + 1];
    float[] z = new float[BOLT_STEPS + 1];
    for (int i = 1; i <= BOLT_STEPS; i++) {
      x[i] = x[i - 1] + (random.nextInt(5) - 2) * 0.375F;
      z[i] = z[i - 1] + (random.nextInt(5) - 2) * 0.375F;
    }
    collector.submitCustomGeometry(
        poseStack,
        RenderTypes.lightning(),
        (pose, buffer) -> {
          float step = (float) Ground.SKY / BOLT_STEPS;
          for (int i = 0; i < BOLT_STEPS; i++) {
            float y = i * step;
            beam(buffer, pose, x[i], y, z[i], x[i + 1], y + step, z[i + 1], 0.09F, WHITE, strength);
            beam(
                buffer,
                pose,
                x[i],
                y,
                z[i],
                x[i + 1],
                y + step,
                z[i + 1],
                0.25F,
                SPARK,
                strength * 0.35F);
          }
        });
  }

  /** A square beam between two points, one above the other. */
  private static void beam(
      VertexConsumer buffer,
      PoseStack.Pose pose,
      float x,
      float y,
      float z,
      float topX,
      float topY,
      float topZ,
      float width,
      int color,
      float alpha) {
    int argb = ARGB.color(alpha, color);
    for (int side = 0; side < 4; side++) {
      float x1 = side == 0 || side == 3 ? -width : width;
      float z1 = side < 2 ? -width : width;
      float x2 = side < 2 ? width : -width;
      float z2 = side == 0 || side == 3 ? -width : width;
      both(
          buffer,
          pose,
          argb,
          new float[] {x + x1, y, z + z1},
          new float[] {x + x2, y, z + z2},
          new float[] {topX + x2, topY, topZ + z2},
          new float[] {topX + x1, topY, topZ + z1});
    }
  }

  /** Lightning is drawn from one side only, so each face is written from both. */
  private static void both(
      VertexConsumer buffer, PoseStack.Pose pose, int color, float[]... corners) {
    for (int i = 0; i < 8; i++) {
      float[] corner = corners[i < 4 ? i : 7 - i];
      buffer.addVertex(pose, corner[0], corner[1], corner[2]).setColor(color);
    }
  }

  private static void ring(
      SpellRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
    RandomSource random = RandomSource.create(state.seed * 31L + (int) state.ageInTicks / 2);
    float strength = Mth.clamp((state.kind.linger() - state.ageInTicks) / 5, 0, 1);
    float[] heights = new float[RING_POINTS];
    for (int i = 0; i < RING_POINTS; i++) {
      heights[i] = (2 + random.nextInt(4) * 2) / 16F;
    }
    collector.submitCustomGeometry(
        poseStack,
        RenderTypes.lightning(),
        (pose, buffer) -> {
          for (int i = 0; i < RING_POINTS; i++) {
            Vec3 a = state.points.get(i);
            Vec3 b = state.points.get(i + 1);
            if (Math.abs(a.y) < STEEP && Math.abs(b.y) < STEEP) {
              tooth(buffer, pose, a, b, heights[i], ARGB.color(strength * 0.9F, WHITE));
              tooth(buffer, pose, a, b, heights[i] + 0.35F, ARGB.color(strength * 0.4F, SPARK));
            }
          }
        });
  }

  private static void tooth(
      VertexConsumer buffer, PoseStack.Pose pose, Vec3 a, Vec3 b, float height, int color) {
    float y = (float) Math.max(a.y, b.y);
    both(
        buffer,
        pose,
        color,
        new float[] {(float) a.x, y, (float) a.z},
        new float[] {(float) b.x, y, (float) b.z},
        new float[] {(float) b.x, y + height, (float) b.z},
        new float[] {(float) a.x, y + height, (float) a.z});
  }
}
