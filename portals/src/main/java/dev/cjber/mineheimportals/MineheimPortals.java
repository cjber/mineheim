package dev.cjber.mineheimportals;

import dev.cjber.mineheimportals.network.OpenPortalScreenPayload;
import dev.cjber.mineheimportals.network.SetPortalNamePayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/** Registers the wooden portal block, its block entity, the item and the naming packets. */
public final class MineheimPortals implements ModInitializer {
  public static final String MOD_ID = "mineheim_portals";

  public static WoodenPortalBlock WOODEN_PORTAL;
  public static BlockEntityType<WoodenPortalBlockEntity> WOODEN_PORTAL_ENTITY;
  public static Item WOODEN_PORTAL_ITEM;

  private static Identifier id(String path) {
    return Identifier.fromNamespaceAndPath(MOD_ID, path);
  }

  @Override
  public void onInitialize() {
    ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id("wooden_portal"));
    WOODEN_PORTAL =
        Registry.register(
            BuiltInRegistries.BLOCK,
            blockKey,
            new WoodenPortalBlock(
                BlockBehaviour.Properties.of()
                    .setId(blockKey)
                    .strength(3.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .lightLevel(WoodenPortalBlock::lightLevel)
                    .pushReaction(PushReaction.BLOCK)
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)));
    WOODEN_PORTAL_ENTITY =
        Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("wooden_portal"),
            FabricBlockEntityTypeBuilder.create(WoodenPortalBlockEntity::new, WOODEN_PORTAL)
                .build());
    ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id("wooden_portal"));
    WOODEN_PORTAL_ITEM =
        Registry.register(
            BuiltInRegistries.ITEM,
            itemKey,
            new BlockItem(
                WOODEN_PORTAL, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));

    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
        .register(output -> output.accept(WOODEN_PORTAL_ITEM));

    PayloadTypeRegistry.clientboundPlay()
        .register(OpenPortalScreenPayload.TYPE, OpenPortalScreenPayload.CODEC);
    PayloadTypeRegistry.serverboundPlay()
        .register(SetPortalNamePayload.TYPE, SetPortalNamePayload.CODEC);
    ServerPlayNetworking.registerGlobalReceiver(
        SetPortalNamePayload.TYPE,
        (payload, context) ->
            context
                .server()
                .execute(() ->
                    WoodenPortalBlock.handleSetName(
                        context.player(), payload.pos(), payload.name())));
  }
}
