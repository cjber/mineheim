package dev.cjber.mineheimsmithy;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Registers the smith's forge, its menu and the level an upgraded item carries. */
public final class MineheimSmithy implements ModInitializer {
  public static final String MOD_ID = "mineheim_smithy";

  public static final DataComponentType<Integer> LEVEL =
      DataComponentType.<Integer>builder()
          .persistent(ExtraCodecs.intRange(1, ItemLevel.MAX))
          .networkSynchronized(ByteBufCodecs.VAR_INT)
          .build();

  public static ForgeBlock FORGE;
  public static MenuType<ForgeMenu> FORGE_MENU;

  static Identifier id(String path) {
    return Identifier.fromNamespaceAndPath(MOD_ID, path);
  }

  @Override
  public void onInitialize() {
    Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("level"), LEVEL);
    ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id("forge"));
    FORGE =
        Registry.register(
            BuiltInRegistries.BLOCK,
            blockKey,
            new ForgeBlock(
                BlockBehaviour.Properties.of()
                    .setId(blockKey)
                    .mapColor(MapColor.STONE)
                    .requiresCorrectToolForDrops()
                    .strength(3.5F)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .lightLevel(state -> 9)));
    ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id("forge"));
    Item item =
        Registry.register(
            BuiltInRegistries.ITEM,
            itemKey,
            new BlockItem(FORGE, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
    FORGE_MENU =
        Registry.register(
            BuiltInRegistries.MENU,
            id("forge"),
            new MenuType<>(ForgeMenu::new, FeatureFlags.VANILLA_SET));

    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
        .register(output -> output.accept(item));
  }
}
