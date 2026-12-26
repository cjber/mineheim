package dev.cjber.mineheimwilds;

import com.mojang.serialization.Codec;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Which tiers' bosses have been defeated, shared by everyone in the world and saved with it. */
public final class Progress extends SavedData {
  private static final Codec<Progress> CODEC =
      Tier.CODEC
          .listOf()
          .fieldOf("defeated")
          .codec()
          .xmap(Progress::new, progress -> List.copyOf(progress.defeated));

  public static final SavedDataType<Progress> TYPE =
      new SavedDataType<>(
          MineheimWilds.id("progress"), Progress::new, CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

  private final Set<Tier> defeated = EnumSet.noneOf(Tier.class);

  private Progress() {}

  private Progress(List<Tier> defeated) {
    this.defeated.addAll(defeated);
  }

  public static Progress get(MinecraftServer server) {
    return server.overworld().getDataStorage().computeIfAbsent(TYPE);
  }

  /** Whether the boss of this tier has been defeated in this world. */
  public boolean defeated(Tier tier) {
    return defeated.contains(tier);
  }

  public void markDefeated(Tier tier) {
    if (defeated.add(tier)) {
      setDirty();
    }
  }
}
