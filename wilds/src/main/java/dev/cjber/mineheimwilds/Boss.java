package dev.cjber.mineheimwilds;

import java.util.Locale;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/** The boss of each tier, and the material it leaves for better tools. */
public enum Boss {
  SKOVHORN(Tier.MEADOWS, "hard_antler"),
  ROTVID(Tier.BLACK_FOREST, "heartroot"),
  MOSEKONG(Tier.SWAMP, "bog_eye"),
  ISGRIM(Tier.MOUNTAINS, "frost_fang"),
  SOLBRAND(Tier.PLAINS, "ember_heart");

  private final String id = name().toLowerCase(Locale.ROOT);
  private final Tier tier;
  private final Item spoil;

  Boss(Tier tier, String spoil) {
    this.tier = tier;
    ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, MineheimWilds.id(spoil));
    this.spoil =
        Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
  }

  /** The path of the boss's own ids, such as its entity type {@code mineheim_wilds:skovhorn}. */
  public String id() {
    return id;
  }

  public Tier tier() {
    return tier;
  }

  /** The material every player who fought the boss gets. */
  public Item spoil() {
    return spoil;
  }

  static void register() {
    // Loading the class registers the materials.
  }
}
