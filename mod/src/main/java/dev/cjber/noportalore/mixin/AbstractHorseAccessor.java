package dev.cjber.noportalore.mixin;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Horses, donkeys, mules and llamas keep their chest contents in a protected field. */
@Mixin(AbstractHorse.class)
public interface AbstractHorseAccessor {
  @Accessor("inventory")
  SimpleContainer noportalore$inventory();
}
