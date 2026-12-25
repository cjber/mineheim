package dev.cjber.mineheimwilds.mixin;

import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import java.util.Map;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the game has worked out so far of which chunks can hold a structure. */
@Mixin(StructureCheck.class)
public interface StructureCheckAccessor {
  @Accessor("featureChecks")
  Map<Structure, Long2BooleanMap> mineheimWilds$featureChecks();
}
