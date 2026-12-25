package dev.cjber.mineheimwilds.mixin;

import dev.cjber.mineheimwilds.boss.BossMob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

/** Lets a boss push through leaves, since it breaks no blocks and would be stuck under a tree. */
@Mixin(LeavesBlock.class)
abstract class LeavesBlockMixin extends Block {
  private LeavesBlockMixin(Properties properties) {
    super(properties);
  }

  @Override
  protected VoxelShape getCollisionShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return context instanceof EntityCollisionContext entity && entity.getEntity() instanceof BossMob
        ? Shapes.empty()
        : super.getCollisionShape(state, level, pos, context);
  }
}
