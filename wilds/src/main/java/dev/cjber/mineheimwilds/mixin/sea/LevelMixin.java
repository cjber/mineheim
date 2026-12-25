package dev.cjber.mineheimwilds.mixin.sea;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimwilds.sea.Serpent;
import dev.cjber.mineheimwilds.sea.SerpentLevel;
import dev.cjber.mineheimwilds.sea.SerpentPart;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class LevelMixin implements SerpentLevel {
  @Unique private final List<Serpent> mineheim_wilds$serpents = new ArrayList<>();

  @Override
  public List<Serpent> mineheim_wilds$serpents() {
    return mineheim_wilds$serpents;
  }

  /** Lets arrows, swords and the crosshair find the body. A hull never rams it. */
  @ModifyReturnValue(
      method =
          "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
      at = @At("RETURN"))
  private List<Entity> mineheim_wilds$withSerpents(
      List<Entity> found, @Nullable Entity except, AABB box, Predicate<? super Entity> selector) {
    if (mineheim_wilds$serpents.isEmpty()) {
      return found;
    }
    List<Entity> all = new ArrayList<>(found);
    if (except instanceof AbstractBoat) {
      all.removeIf(entity -> entity instanceof Serpent);
      return all;
    }
    for (Serpent serpent : mineheim_wilds$serpents) {
      if (serpent != except) {
        for (SerpentPart part : serpent.parts()) {
          if (part.getBoundingBox().intersects(box) && selector.test(part)) {
            all.add(part);
          }
        }
      }
    }
    return all;
  }
}
