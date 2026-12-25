package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What a boss wants on its offering stone. */
public record Offering(Item item, int count) {
  public static Offering of(Boss boss) {
    return switch (boss) {
      case SKOVHORN -> new Offering(Items.LEATHER, 8);
      case ROTVID -> new Offering(Items.COPPER_INGOT, 8);
      case MOSEKONG -> new Offering(Items.IRON_INGOT, 8);
      case ISGRIM -> new Offering(Items.GOLD_INGOT, 8);
      case SOLBRAND -> new Offering(Items.DIAMOND, 4);
    };
  }

  public ItemStack stack() {
    return new ItemStack(item, count);
  }

  boolean acceptedBy(ItemStack held) {
    return held.is(item) && held.getCount() >= count;
  }
}
