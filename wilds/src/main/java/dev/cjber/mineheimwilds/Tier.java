package dev.cjber.mineheimwilds;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;

/** A step of the journey, easiest first, with the strength of the hostile mobs that spawn in it. */
public enum Tier implements StringRepresentable {
  MEADOWS(1.0F, 1.0F, 0.0F, 0.0F),
  BLACK_FOREST(1.25F, 1.15F, 0.10F, 0.02F),
  SWAMP(1.5F, 1.3F, 0.15F, 0.04F),
  MOUNTAINS(1.75F, 1.45F, 0.20F, 0.06F),
  PLAINS(2.0F, 1.6F, 0.25F, 0.08F);

  public static final Codec<Tier> CODEC = StringRepresentable.fromEnum(Tier::values);

  private final String name = name().toLowerCase(Locale.ROOT);
  private final TagKey<Biome> biomes =
      TagKey.create(Registries.BIOME, MineheimWilds.id("tier/" + name));
  private final float health;
  private final float damage;
  private final float oneStarChance;
  private final float twoStarChance;

  Tier(float health, float damage, float oneStarChance, float twoStarChance) {
    this.health = health;
    this.damage = damage;
    this.oneStarChance = oneStarChance;
    this.twoStarChance = twoStarChance;
  }

  /** The biomes of this tier, as the tag {@code mineheim_wilds:tier/<name>}. */
  public TagKey<Biome> biomes() {
    return biomes;
  }

  /** What the maximum health of a hostile mob is multiplied by. */
  public float health() {
    return health;
  }

  /** What the damage a hostile mob deals is multiplied by. */
  public float damage() {
    return damage;
  }

  public float oneStarChance() {
    return oneStarChance;
  }

  public float twoStarChance() {
    return twoStarChance;
  }

  @Override
  public String getSerializedName() {
    return name;
  }
}
