package dev.cjber.mineheimportals;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;

/** Raises the whole portal at once: snow or a tall plant under a lone part would break it. */
final class WoodenPortalItem extends BlockItem {
  private final WoodenPortalBlock portal;

  WoodenPortalItem(WoodenPortalBlock portal, Item.Properties properties) {
    super(portal, properties);
    this.portal = portal;
  }

  @Override
  protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
    portal.raise(
        context.getLevel(), context.getClickedPos(), state.getValue(WoodenPortalBlock.FACING));
    return true;
  }
}
