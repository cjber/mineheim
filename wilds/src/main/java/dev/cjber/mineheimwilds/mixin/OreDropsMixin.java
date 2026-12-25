package dev.cjber.mineheimwilds.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.cjber.mineheimwilds.journey.OreGate;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Only a player's own digging asks for the right tool, so explosions and mobs that break blocks
 * would hand out ores that no pickaxe can dig yet.
 */
@Mixin(BlockBehaviour.class)
abstract class OreDropsMixin {
  @WrapMethod(method = "getDrops")
  private List<ItemStack> mineheimWilds$needsItsPickaxe(
      BlockState state, LootParams.Builder params, Operation<List<ItemStack>> original) {
    return OreGate.keeps(state, params.getOptionalParameter(LootContextParams.TOOL))
        ? List.of()
        : original.call(state, params);
  }
}
