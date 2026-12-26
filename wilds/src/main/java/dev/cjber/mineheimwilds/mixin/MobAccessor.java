package dev.cjber.mineheimwilds.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a raid give its mobs a goal. */
@Mixin(Mob.class)
public interface MobAccessor {
  @Accessor
  GoalSelector getGoalSelector();
}
