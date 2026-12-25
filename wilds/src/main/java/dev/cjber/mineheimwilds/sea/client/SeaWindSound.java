package dev.cjber.mineheimwilds.sea.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** Wind that rises and falls with the swell. */
final class SeaWindSound extends AbstractTickableSoundInstance {
  private final LocalPlayer player;

  SeaWindSound(LocalPlayer player) {
    super(SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
    this.player = player;
    looping = true;
    delay = 0;
    volume = 0.01f;
    pitch = 0.6f;
  }

  @Override
  public void tick() {
    float storm = SeaClient.storm();
    if (player.isRemoved() || storm <= 0) {
      stop();
      return;
    }
    x = player.getX();
    y = player.getY();
    z = player.getZ();
    float swell = Mth.sin(player.tickCount * 0.045f);
    volume = storm * (0.5f + 0.25f * swell);
    pitch = 0.6f + 0.1f * swell;
  }
}
