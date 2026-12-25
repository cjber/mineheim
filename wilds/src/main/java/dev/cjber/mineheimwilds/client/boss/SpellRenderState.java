package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.boss.Spell;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
final class SpellRenderState extends EntityRenderState {
  /** A piece of the ground that a mark lies on, seen from the spell. */
  record Patch(float minX, float minZ, float maxX, float maxZ, float y) {}

  Spell.Kind kind = Spell.Kind.BOLT;
  int seed;
  float turn;
  Vec3 lump = Vec3.ZERO;
  final List<Patch> patches = new ArrayList<>();

  /** Where flames stand, or the edge of a ring runs. */
  final List<Vec3> points = new ArrayList<>();
}
