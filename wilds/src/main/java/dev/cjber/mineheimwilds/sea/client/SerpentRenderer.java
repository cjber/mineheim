package dev.cjber.mineheimwilds.sea.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.sea.Serpent;
import dev.cjber.mineheimwilds.sea.SerpentPart;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the head, then each length of the body along the path behind it. */
final class SerpentRenderer extends EntityRenderer<Serpent, SerpentRenderState> {
  private static final Identifier TEXTURE = MineheimWilds.id("textures/entity/serpent/serpent.png");
  private static final Identifier EYES =
      MineheimWilds.id("textures/entity/serpent/serpent_eyes.png");

  /** How strongly a level stretch of body rolls its fin upright from one length to the next. */
  private static final float RIGHTING = 0.35f;

  private final SerpentHeadModel head;
  private final Body[] body = new Body[Serpent.SEGMENTS];

  SerpentRenderer(EntityRendererProvider.Context context) {
    super(context);
    head = new SerpentHeadModel(context.bakeLayer(SerpentModels.HEAD));
    Function<ModelLayerLocation, Body> bake = layer -> new Body(context.bakeLayer(layer));
    Body large = bake.apply(SerpentModels.LARGE);
    Body medium = bake.apply(SerpentModels.MEDIUM);
    Body small = bake.apply(SerpentModels.SMALL);
    Body tail = bake.apply(SerpentModels.TAIL);
    for (int i = 0; i < body.length; i++) {
      body[i] = i == body.length - 1 ? tail : i >= 12 ? small : i >= 9 || i < 3 ? medium : large;
    }
  }

  @Override
  public SerpentRenderState createRenderState() {
    return new SerpentRenderState();
  }

  @Override
  protected AABB getBoundingBoxForCulling(Serpent serpent) {
    return serpent.bodyBox().inflate(1.5);
  }

  @Override
  public void extractRenderState(Serpent serpent, SerpentRenderState state, float partialTicks) {
    super.extractRenderState(serpent, state, partialTicks);
    state.jaw = serpent.jaw(partialTicks);
    state.hurt = serpent.hurtTime > 0 || serpent.deathTime > 0;

    Vec3 origin = serpent.getPosition(partialTicks);
    Vec3[] middles = new Vec3[state.places.length];
    middles[0] = origin.add(0, serpent.getBbHeight() / 2, 0);
    SerpentPart[] parts = serpent.parts();
    for (int i = 0; i < parts.length; i++) {
      middles[i + 1] = parts[i].middle(partialTicks);
    }
    float pitch = serpent.getXRot(partialTicks);
    float yaw = serpent.getYRot(partialTicks);
    Vector3f forward = Vec3.directionFromRotation(pitch, yaw).toVector3f();
    Vector3f up = Vec3.directionFromRotation(pitch - 90, yaw).toVector3f();
    for (int i = 0; i < middles.length; i++) {
      if (i > 0) {
        Vec3 behind = middles[Math.min(i + 1, middles.length - 1)];
        Vector3f next = middles[i - 1].subtract(behind).toVector3f();
        if (next.lengthSquared() > 1.0E-6f) {
          next.normalize();
          new Quaternionf().rotationTo(forward, next).transform(up);
          forward = next;
          right(up, forward);
        }
      }
      state.places[i].set(middles[i].subtract(origin).toVector3f());
      Vector3f left = new Vector3f(up).cross(forward).normalize();
      new Matrix3f(left, new Vector3f(up).negate(), new Vector3f(forward).negate())
          .getNormalizedRotation(state.turns[i]);
      state.lights[i] =
          LevelRenderer.getLightCoords(serpent.level(), BlockPos.containing(middles[i]));
    }
  }

  /** Rolls the body so that its fin stands up, except where the body itself points up or down. */
  private static void right(Vector3f up, Vector3f forward) {
    float level = 1 - Math.abs(forward.y);
    up.lerp(new Vector3f(0, 1, 0), RIGHTING * level);
    up.sub(new Vector3f(forward).mul(up.dot(forward))).normalize();
  }

  @Override
  public void submit(
      SerpentRenderState state,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      CameraRenderState camera) {
    RenderType skin = RenderTypes.entityCutout(TEXTURE);
    int overlay = OverlayTexture.pack(0, state.hurt);
    for (int i = 0; i < state.places.length; i++) {
      poseStack.pushPose();
      poseStack.translate(state.places[i].x, state.places[i].y, state.places[i].z);
      poseStack.mulPose(state.turns[i]);
      if (i == 0) {
        collector.submitModel(
            head, state, poseStack, skin, state.lights[0], overlay, state.outlineColor, null);
        collector
            .order(1)
            .submitModel(
                head,
                state,
                poseStack,
                RenderTypes.eyes(EYES),
                state.lights[0],
                OverlayTexture.NO_OVERLAY,
                state.outlineColor,
                null);
      } else {
        // Every other length is a touch slimmer, so the overlaps read as rings and never flicker.
        float girth = i % 2 == 0 ? 0.95f : 1;
        poseStack.scale(girth, girth, 1);
        collector.submitModel(
            body[i - 1],
            state,
            poseStack,
            skin,
            state.lights[i],
            overlay,
            state.outlineColor,
            null);
      }
      poseStack.popPose();
    }
    super.submit(state, poseStack, collector, camera);
  }

  private static final class Body extends EntityModel<SerpentRenderState> {
    Body(ModelPart root) {
      super(root);
    }
  }
}
