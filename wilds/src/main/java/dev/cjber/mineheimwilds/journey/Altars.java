package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Tier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** The altar structures: one kind for each tier, placed by the data pack files of the same name. */
public final class Altars {
  static final StructureType<AltarStructure> STRUCTURE =
      Registry.register(
          BuiltInRegistries.STRUCTURE_TYPE, MineheimWilds.id("altar"), () -> AltarStructure.CODEC);

  static final StructurePieceType PIECE =
      Registry.register(
          BuiltInRegistries.STRUCTURE_PIECE,
          MineheimWilds.id("altar"),
          (StructurePieceType.ContextlessType) AltarPiece::new);

  private Altars() {}

  static void register() {}

  public static ResourceKey<Structure> structure(Tier tier) {
    return ResourceKey.create(Registries.STRUCTURE, MineheimWilds.id(name(tier)));
  }

  public static ResourceKey<StructureSet> structureSet(Tier tier) {
    return ResourceKey.create(Registries.STRUCTURE_SET, MineheimWilds.id(name(tier)));
  }

  private static String name(Tier tier) {
    return tier.getSerializedName() + "_altar";
  }
}
