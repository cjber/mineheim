package dev.cjber.mineheimmead;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Registers the fermenter, three mead bases and the three meads they ferment into. */
public final class MineheimMead implements ModInitializer {
  public static final String MOD_ID = "mineheim_mead";

  /** Five minutes, the length of every mead. */
  public static final int MEAD_TICKS = 6000;

  private static final Map<Kind, Item> BASES = new EnumMap<>(Kind.class);
  private static final Map<Kind, Item> MEADS = new EnumMap<>(Kind.class);
  public static Block fermenter;

  private static Identifier id(String path) {
    return Identifier.fromNamespaceAndPath(MOD_ID, path);
  }

  private static <T extends Item> T item(
      String path, java.util.function.Function<Item.Properties, T> make, Item.Properties props) {
    ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(path));
    return Registry.register(BuiltInRegistries.ITEM, key, make.apply(props.setId(key)));
  }

  /** The mead a fermenter filled with this kind gives. */
  public static Item mead(Kind kind) {
    return MEADS.get(kind);
  }

  public static Item base(Kind kind) {
    return BASES.get(kind);
  }

  /** The kind a base item starts, or null when the stack is not a mead base. */
  public static Kind baseKind(ItemStack stack) {
    for (Map.Entry<Kind, Item> entry : BASES.entrySet()) {
      if (stack.is(entry.getValue())) {
        return entry.getKey();
      }
    }
    return null;
  }

  private static List<MobEffectInstance> effects(Kind kind) {
    return switch (kind) {
      case HEALING -> List.of(new MobEffectInstance(MobEffects.REGENERATION, MEAD_TICKS, 1));
      case SWIFTNESS ->
          List.of(
              new MobEffectInstance(MobEffects.SPEED, MEAD_TICKS, 1),
              new MobEffectInstance(MobEffects.JUMP_BOOST, MEAD_TICKS, 0));
      case WARDING -> List.of(new MobEffectInstance(MobEffects.RESISTANCE, MEAD_TICKS, 0));
      case EMPTY -> throw new IllegalArgumentException("no mead for an empty fermenter");
    };
  }

  @Override
  public void onInitialize() {
    ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id("mead_fermenter"));
    fermenter =
        Registry.register(
            BuiltInRegistries.BLOCK,
            blockKey,
            new FermenterBlock(
                BlockBehaviour.Properties.of()
                    .setId(blockKey)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)));
    Item fermenterItem =
        item(
            "mead_fermenter",
            p -> new BlockItem(fermenter, p),
            new Item.Properties().useBlockDescriptionPrefix());

    for (Kind kind : Kind.values()) {
      if (kind == Kind.EMPTY) {
        continue;
      }
      String name = kind.getSerializedName();
      BASES.put(kind, item(name + "_mead_base", Item::new, new Item.Properties().stacksTo(16)));
      Consumable drink =
          Consumable.builder()
              .consumeSeconds(1.6f)
              .animation(ItemUseAnimation.DRINK)
              .sound(SoundEvents.GENERIC_DRINK)
              .onConsume(new ApplyStatusEffectsConsumeEffect(effects(kind)))
              .build();
      MEADS.put(
          kind,
          item(
              name + "_mead",
              Item::new,
              new Item.Properties().stacksTo(16).component(DataComponents.CONSUMABLE, drink)));
    }

    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS)
        .register(output -> {
          output.accept(fermenterItem);
          BASES.values().forEach(output::accept);
          MEADS.values().forEach(output::accept);
        });
  }
}
