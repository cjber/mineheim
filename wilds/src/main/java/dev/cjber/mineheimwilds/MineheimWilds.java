package dev.cjber.mineheimwilds;

import dev.cjber.mineheimwilds.boss.Bosses;
import dev.cjber.mineheimwilds.journey.Journey;
import dev.cjber.mineheimwilds.raid.Raids;
import dev.cjber.mineheimwilds.sea.Sea;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public final class MineheimWilds implements ModInitializer {
  public static final String MOD_ID = "mineheim_wilds";

  public static Identifier id(String path) {
    return Identifier.fromNamespaceAndPath(MOD_ID, path);
  }

  @Override
  public void onInitialize() {
    Boss.register();
    Danger.register();
    Bosses.register();
    Journey.register();
    Raids.register();
    Sea.register();
  }
}
