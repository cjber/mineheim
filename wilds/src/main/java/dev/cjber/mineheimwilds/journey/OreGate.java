package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Which ores need a boss's pickaxe. The tool tags decide which pickaxe is good enough. */
public final class OreGate {
  private record Gate(TagKey<Block> ores, Item pickaxe) {}

  private static final List<Gate> GATES =
      List.of(
          new Gate(ores("antler"), Pickaxes.ANTLER),
          new Gate(ores("rooted"), Pickaxes.ROOTED),
          new Gate(ores("bog_iron"), Pickaxes.BOG_IRON),
          new Gate(ores("frost"), Pickaxes.FROST));

  private OreGate() {}

  private static TagKey<Block> ores(String pickaxe) {
    return TagKey.create(Registries.BLOCK, MineheimWilds.id("needs_" + pickaxe + "_tool"));
  }

  static void register() {
    AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
      if (!level.isClientSide() && !player.hasInfiniteMaterials() && !player.isSpectator()) {
        hint(player, level.getBlockState(pos)).ifPresent(player::sendOverlayMessage);
      }
      return InteractionResult.PASS;
    });
  }

  /** Whether an ore gives nothing to this tool, or to whatever broke it without one. */
  public static boolean keeps(BlockState state, @Nullable ItemInstance tool) {
    if (GATES.stream().noneMatch(gate -> state.is(gate.ores()))) {
      return false;
    }
    Tool digging = tool == null ? null : tool.get(DataComponents.TOOL);
    return digging == null || !digging.isCorrectForDrops(state);
  }

  static Optional<Component> hint(Player player, BlockState state) {
    if (player.hasCorrectToolForDrops(state)) {
      return Optional.empty();
    }
    return GATES.stream()
        .filter(gate -> state.is(gate.ores()))
        .findFirst()
        .map(gate ->
            Component.translatable(
                "ore.mineheim_wilds.needs",
                state.getBlock().getName(),
                gate.pickaxe().getDefaultInstance().getHoverName()));
  }
}
