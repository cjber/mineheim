package dev.cjber.mineheimportals;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The name of a portal, held by its bottom middle part. */
public final class WoodenPortalBlockEntity extends BlockEntity {
  private String name = "";
  private int tick;

  public WoodenPortalBlockEntity(BlockPos pos, BlockState state) {
    super(MineheimPortals.WOODEN_PORTAL_ENTITY, pos, state);
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    if (!this.name.equals(name)) {
      this.name = name;
      this.setChanged();
    }
  }

  @Override
  protected void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    output.putString("name", name);
  }

  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    name = PortalNetwork.cleanName(input.getStringOr("name", ""));
  }

  @Override
  public ClientboundBlockEntityDataPacket getUpdatePacket() {
    return ClientboundBlockEntityDataPacket.create(this);
  }

  @Override
  public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
    return this.saveCustomOnly(registries);
  }

  public static void serverTick(
      Level level, BlockPos pos, BlockState state, WoodenPortalBlockEntity entity) {
    if (!(level instanceof ServerLevel server)) {
      return;
    }
    if (++entity.tick < 20) {
      return;
    }
    entity.tick = 0;
    PortalNetwork network = PortalNetwork.get(server);
    PortalNetwork.Key key = WoodenPortalBlock.key(state, pos, server.dimension());
    if (!network.contains(key)) {
      network.add(key, entity.name);
      network.syncLoaded(server.getServer());
      return;
    }
    boolean linked = network.partner(key) != null;
    WoodenPortalBlock.applyLinked(server, key, linked);
  }
}
