package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Tier;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The path from tier to tier: altars, the carved rune, pickaxes, and the powers of the bosses. */
public final class Journey {
  public static final Block OFFERING_STONE =
      block(
          "offering_stone",
          OfferingStone::new,
          BlockBehaviour.Properties.of()
              .mapColor(MapColor.STONE)
              .strength(-1, 3600000)
              .noLootTable()
              .noOcclusion()
              .pushReaction(PushReaction.BLOCK)
              .sound(SoundType.STONE)
              .lightLevel(state -> 7));

  public static final Block RUNESTONE =
      block(
          "runestone",
          Runestone::new,
          BlockBehaviour.Properties.of()
              .mapColor(MapColor.STONE)
              .strength(2, 6)
              .requiresCorrectToolForDrops()
              .sound(SoundType.STONE)
              .lightLevel(state -> 5));

  public static final Item CARVED_RUNE =
      item("carved_rune", CarvedRune::new, lore("item.mineheim_wilds.carved_rune.lore"));

  private static final Map<Boss, Block> TROPHIES = new EnumMap<>(Boss.class);

  static {
    for (Boss boss : Boss.values()) {
      String name = boss.id() + "_trophy";
      Block trophy =
          block(
              name,
              properties -> new Trophy(boss, properties),
              BlockBehaviour.Properties.of()
                  .strength(1)
                  .noOcclusion()
                  .pushReaction(PushReaction.DESTROY)
                  .sound(SoundType.WOOD)
                  .lightLevel(state -> boss == Boss.SOLBRAND ? 7 : 0));
      TROPHIES.put(boss, trophy);
      item(
          name,
          properties -> new BlockItem(trophy, properties),
          lore("power.mineheim_wilds." + boss.id() + ".lore")
              .useBlockDescriptionPrefix()
              .rarity(Rarity.RARE)
              .fireResistant());
    }
  }

  private Journey() {}

  public static void register() {
    Pickaxes.register();
    Altars.register();
    CarvedRune.register();
    Powers.register();
    OreGate.register();
    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
        .register(output -> {
          output.accept(CARVED_RUNE);
          Pickaxes.ALL.forEach(output::accept);
        });
    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
        .register(output -> TROPHIES.values().forEach(output::accept));
  }

  public static Block trophy(Boss boss) {
    return TROPHIES.get(boss);
  }

  static Boss boss(Tier tier) {
    for (Boss boss : Boss.values()) {
      if (boss.tier() == tier) {
        return boss;
      }
    }
    throw new IllegalArgumentException("No boss in " + tier);
  }

  static Item item(
      String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
    ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, MineheimWilds.id(name));
    return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
  }

  private static Block block(
      String name,
      Function<BlockBehaviour.Properties, Block> factory,
      BlockBehaviour.Properties properties) {
    ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, MineheimWilds.id(name));
    return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
  }

  private static Item.Properties lore(String key) {
    return new Item.Properties()
        .component(
            DataComponents.LORE,
            new ItemLore(
                List.of(
                    Component.translatable(key)
                        .withStyle(style -> style.withItalic(false).withColor(0xAAAAAA)))));
  }
}
