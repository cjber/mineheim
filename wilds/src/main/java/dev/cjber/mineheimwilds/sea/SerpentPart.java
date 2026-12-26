package dev.cjber.mineheimwilds.sea;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** One length of the serpent's body. A blow to it is a blow to the serpent. */
public final class SerpentPart extends Entity {
  private final Serpent serpent;
  private final EntityDimensions size;

  SerpentPart(Serpent serpent, float width) {
    super(serpent.getType(), serpent.level());
    this.serpent = serpent;
    this.size = EntityDimensions.scalable(width, width);
    refreshDimensions();
  }

  public Serpent serpent() {
    return serpent;
  }

  /** The middle of this length, between ticks. */
  public Vec3 middle(float partialTicks) {
    return getPosition(partialTicks).add(0, size.height() / 2, 0);
  }

  void place(Vec3 middle, boolean settled) {
    if (!settled) {
      setPos(middle.x, middle.y - size.height() / 2, middle.z);
    }
    setOldPosAndRot();
    setPos(middle.x, middle.y - size.height() / 2, middle.z);
  }

  @Override
  public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
    return serpent.hurtServer(level, source, damage);
  }

  @Override
  public void thunderHit(ServerLevel level, LightningBolt bolt) {}

  @Override
  public boolean isPickable() {
    return serpent.isPickable();
  }

  @Override
  public boolean is(Entity other) {
    return this == other || serpent == other;
  }

  @Override
  public EntityDimensions getDimensions(Pose pose) {
    return size;
  }

  @Override
  public boolean shouldBeSaved() {
    return false;
  }

  @Override
  public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
    throw new UnsupportedOperationException();
  }

  @Override
  protected void defineSynchedData(SynchedEntityData.Builder builder) {}

  @Override
  protected void readAdditionalSaveData(ValueInput input) {}

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {}
}
