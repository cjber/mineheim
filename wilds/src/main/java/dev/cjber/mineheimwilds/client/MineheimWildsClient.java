package dev.cjber.mineheimwilds.client;

import dev.cjber.mineheimwilds.client.boss.BossRenderers;
import dev.cjber.mineheimwilds.client.journey.JourneyClient;
import dev.cjber.mineheimwilds.sea.client.SeaClient;
import net.fabricmc.api.ClientModInitializer;

public final class MineheimWildsClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    BossRenderers.register();
    JourneyClient.register();
    SeaClient.register();
  }
}
