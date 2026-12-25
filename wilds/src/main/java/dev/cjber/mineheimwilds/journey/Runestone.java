package dev.cjber.mineheimwilds.journey;

import com.mojang.serialization.MapCodec;
import dev.cjber.mineheimwilds.Tier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** A carved block in an altar's standing stones, cut from the stone of its tier. */
public final class Runestone extends Block {
  private static final MapCodec<Runestone> CODEC = simpleCodec(Runestone::new);

  Runestone(BlockBehaviour.Properties properties) {
    super(properties);
    registerDefaultState(stateDefinition.any().setValue(OfferingStone.TIER, Tier.MEADOWS));
  }

  @Override
  protected MapCodec<Runestone> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(OfferingStone.TIER);
  }
}
