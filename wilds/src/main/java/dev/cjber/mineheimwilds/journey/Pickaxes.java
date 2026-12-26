package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;

/** The four pickaxes, each made with a boss's spoil and each opening the ores of the next tier. */
public final class Pickaxes {
  public static final Item ANTLER = pickaxe("antler", 300, 4.5F, 1, 10);
  public static final Item ROOTED = pickaxe("rooted", 500, 5.5F, 1, 14);
  public static final Item BOG_IRON = pickaxe("bog_iron", 750, 6.5F, 2, 14);
  public static final Item FROST = pickaxe("frost", 1561, 8, 3, 12);

  static final List<Item> ALL = List.of(ANTLER, ROOTED, BOG_IRON, FROST);

  private Pickaxes() {}

  static void register() {}

  private static Item pickaxe(
      String name, int durability, float speed, float damage, int enchantability) {
    TagKey<Block> tooHard =
        TagKey.create(Registries.BLOCK, MineheimWilds.id("incorrect_for_" + name + "_tool"));
    TagKey<Item> repairs =
        TagKey.create(Registries.ITEM, MineheimWilds.id(name + "_tool_materials"));
    ToolMaterial material =
        new ToolMaterial(tooHard, durability, speed, damage, enchantability, repairs);
    return Journey.item(
        name + "_pickaxe", Item::new, new Item.Properties().pickaxe(material, 1, -2.8F));
  }
}
