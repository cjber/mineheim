package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.boss.Move;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;
import org.jspecify.annotations.Nullable;

@Environment(EnvType.CLIENT)
final class BossRenderState extends LivingEntityRenderState {
  final AnimationState moveAnimation = new AnimationState();
  @Nullable Move move;
  float pace = 1;
}
