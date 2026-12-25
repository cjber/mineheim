package dev.cjber.mineheimwilds.sea;

import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;

/** The serpent and what it leaves behind. */
public final class SeaItems {
  /** With Food Overhaul, food fills no hunger bar and only gives its effect. */
  private static final boolean FOOD_OVERHAUL =
      FabricLoader.getInstance().isModLoaded("foodoverhaul");

  public static final EntityType<Serpent> SERPENT =
      Registry.register(
          BuiltInRegistries.ENTITY_TYPE,
          MineheimWilds.id("serpent"),
          EntityType.Builder.of(Serpent::new, MobCategory.MONSTER)
              .sized(1.5f, 1.3f)
              .eyeHeight(0.8f)
              .clientTrackingRange(10)
              .updateInterval(1)
              .notInPeaceful()
              .noSave()
              .build(ResourceKey.create(Registries.ENTITY_TYPE, MineheimWilds.id("serpent"))));

  public static final Holder<MobEffect> RAW_MEAL = meal("serpent_meat", 0x7FA39A, 3, 5, 0);
  public static final Holder<MobEffect> COOKED_MEAL =
      meal("cooked_serpent_meat", 0xC98A4B, 10, 20, 2);

  public static final Item SERPENT_MEAT = food("serpent_meat", RAW_MEAL, 12000, 3, 0.3f);
  public static final Item COOKED_SERPENT_MEAT =
      food("cooked_serpent_meat", COOKED_MEAL, 24000, 9, 0.9f);
  public static final Item SERPENT_SCALE = item("serpent_scale", Item::new, props -> props);
  public static final Item SCALE_SHIELD =
      item(
          "scale_shield",
          ShieldItem::new,
          props ->
              props
                  .durability(560)
                  .repairable(SERPENT_SCALE)
                  .equippableUnswappable(EquipmentSlot.OFFHAND)
                  .delayedComponent(
                      DataComponents.BLOCKS_ATTACKS,
                      context ->
                          new BlocksAttacks(
                              0.25f,
                              1,
                              List.of(
                                  new BlocksAttacks.DamageReduction(90, Optional.empty(), 0, 1)),
                              new BlocksAttacks.ItemDamageFunction(3, 1, 1),
                              Optional.of(context.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)),
                              Optional.of(SoundEvents.SHIELD_BLOCK),
                              Optional.of(SoundEvents.SHIELD_BREAK)))
                  .component(DataComponents.BREAK_SOUND, SoundEvents.SHIELD_BREAK));

  private SeaItems() {}

  static void register() {
    FabricDefaultAttributeRegistry.register(SERPENT, Serpent.attributes());
    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS)
        .register(output -> {
          output.accept(SERPENT_MEAT);
          output.accept(COOKED_SERPENT_MEAT);
        });
    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
        .register(output -> output.accept(SCALE_SHIELD));
    CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
        .register(output -> output.accept(SERPENT_SCALE));
  }

  private static Item item(
      String name, Function<Item.Properties, Item> make, UnaryOperator<Item.Properties> with) {
    ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, MineheimWilds.id(name));
    return Registry.register(
        BuiltInRegistries.ITEM, key, make.apply(with.apply(new Item.Properties().setId(key))));
  }

  private static Item food(
      String name, Holder<MobEffect> meal, int ticks, int nutrition, float saturation) {
    var eaten =
        Consumables.defaultFood()
            .onConsume(
                new ApplyStatusEffectsConsumeEffect(
                    new MobEffectInstance(meal, ticks, 0, false, false, true)))
            .build();
    return item(
        name,
        Item::new,
        props ->
            FOOD_OVERHAUL
                ? props.component(DataComponents.CONSUMABLE, eaten).useCooldown(0.5f)
                : props.food(
                    new FoodProperties.Builder()
                        .nutrition(nutrition)
                        .saturationModifier(saturation)
                        .build(),
                    eaten));
  }

  /** A meal raises health, and stamina and healing too where the pack's mods know of them. */
  private static Holder<MobEffect> meal(
      String name, int color, double health, double stamina, double healing) {
    Identifier id = MineheimWilds.id(name);
    MobEffect effect =
        new Meal(color)
            .addAttributeModifier(Attributes.MAX_HEALTH, id, health, Operation.ADD_VALUE);
    addIfPresent(effect, "staminaattributes", "max_stamina", id, stamina);
    addIfPresent(effect, "healthregenerationoverhaul", "health_regeneration", id, healing);
    return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id, effect);
  }

  private static void addIfPresent(
      MobEffect effect, String mod, String attribute, Identifier id, double amount) {
    if (amount > 0) {
      BuiltInRegistries.ATTRIBUTE
          .get(Identifier.fromNamespaceAndPath(mod, attribute))
          .ifPresent(
              holder -> effect.addAttributeModifier(holder, id, amount, Operation.ADD_VALUE));
    }
  }

  private static final class Meal extends MobEffect {
    Meal(int color) {
      super(MobEffectCategory.BENEFICIAL, color);
    }
  }
}
