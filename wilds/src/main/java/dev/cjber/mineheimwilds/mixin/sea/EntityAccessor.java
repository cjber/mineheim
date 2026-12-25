package dev.cjber.mineheimwilds.mixin.sea;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface EntityAccessor {
  @Accessor("ENTITY_COUNTER")
  static AtomicInteger mineheim_wilds$counter() {
    throw new AssertionError();
  }
}
