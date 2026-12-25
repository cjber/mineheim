package dev.cjber.mineheimwilds.sea.client;

import dev.cjber.mineheimwilds.sea.Serpent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class SerpentRenderState extends EntityRenderState {
  /** The head and then each length of the body, from the entity's own position. */
  final Vector3f[] places = new Vector3f[Serpent.SEGMENTS + 1];

  final Quaternionf[] turns = new Quaternionf[Serpent.SEGMENTS + 1];
  final int[] lights = new int[Serpent.SEGMENTS + 1];
  float jaw;
  boolean hurt;

  SerpentRenderState() {
    for (int i = 0; i < places.length; i++) {
      places[i] = new Vector3f();
      turns[i] = new Quaternionf();
    }
  }
}
