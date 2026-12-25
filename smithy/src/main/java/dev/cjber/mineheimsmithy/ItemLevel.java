package dev.cjber.mineheimsmithy;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * What an item's level does. Only the level is stored on the item: its extra durability, damage and
 * armour are worked out from it whenever the game asks, so nothing can be added twice.
 */
public final class ItemLevel {
  public static final int MAX = 4;
  public static final double DAMAGE_PER_STEP = 0.08;
  public static final double ARMOUR_PER_STEP = 0.5;

  /** Each step above level 1 adds one part in this many of the item's own durability. */
  private static final int DURABILITY_PARTS = 4;

  private ItemLevel() {}

  public static int of(ItemStack stack) {
    return stack.getOrDefault(MineheimSmithy.LEVEL, 1);
  }

  public static ItemStack set(ItemStack stack, int level) {
    stack.set(MineheimSmithy.LEVEL, level);
    return stack;
  }

  private static int steps(ItemStack stack) {
    return of(stack) - 1;
  }

  public static int durability(ItemStack stack, int own) {
    return own + own * steps(stack) / DURABILITY_PARTS;
  }

  public static double damageFactor(ItemStack stack) {
    return 1 + DAMAGE_PER_STEP * steps(stack);
  }

  /** Whether the item is upgraded for damage, armour, or what it shoots or throws. */
  public static boolean canGrow(ItemStack stack) {
    return shoots(stack)
        || isShield(stack)
        || !slots(stack, Attributes.ATTACK_DAMAGE).isEmpty()
        || !slots(stack, Attributes.ARMOR).isEmpty();
  }

  /** Bows, crossbows and tridents: their level also counts for the projectile. */
  public static boolean shoots(ItemStack stack) {
    return stack.getItem() instanceof ProjectileWeaponItem
        || stack.isDamageableItem() && stack.getItem() instanceof ProjectileItem;
  }

  private static boolean isShield(ItemStack stack) {
    return stack.has(DataComponents.BLOCKS_ATTACKS)
        && slots(stack, Attributes.ATTACK_DAMAGE).isEmpty()
        && slots(stack, Attributes.ARMOR).isEmpty();
  }

  private static List<EquipmentSlotGroup> slots(ItemStack stack, Holder<Attribute> attribute) {
    return stack
        .getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
        .modifiers()
        .stream()
        .filter(entry -> entry.attribute().equals(attribute))
        .map(ItemAttributeModifiers.Entry::slot)
        .distinct()
        .toList();
  }

  /** The attribute changes the item's level makes, beside those the item has itself. */
  public static List<ItemAttributeModifiers.Entry> bonuses(ItemStack stack) {
    int steps = steps(stack);
    if (steps == 0) {
      return List.of();
    }
    List<ItemAttributeModifiers.Entry> bonuses = new ArrayList<>();
    for (EquipmentSlotGroup slot : slots(stack, Attributes.ATTACK_DAMAGE)) {
      bonuses.add(
          bonus(
              Attributes.ATTACK_DAMAGE,
              DAMAGE_PER_STEP * steps,
              AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
              slot));
    }
    List<EquipmentSlotGroup> armour =
        isShield(stack) ? List.of(EquipmentSlotGroup.HAND) : slots(stack, Attributes.ARMOR);
    for (EquipmentSlotGroup slot : armour) {
      bonuses.add(
          bonus(
              Attributes.ARMOR,
              ARMOUR_PER_STEP * steps,
              AttributeModifier.Operation.ADD_VALUE,
              slot));
    }
    return bonuses;
  }

  private static ItemAttributeModifiers.Entry bonus(
      Holder<Attribute> attribute,
      double amount,
      AttributeModifier.Operation operation,
      EquipmentSlotGroup slot) {
    return new ItemAttributeModifiers.Entry(
        attribute, new AttributeModifier(MineheimSmithy.id("level"), amount, operation), slot);
  }

  /** The modifier as worn in one slot. Its own id there lets four upgraded armour pieces add up. */
  public static AttributeModifier in(EquipmentSlot slot, AttributeModifier modifier) {
    return new AttributeModifier(
        modifier.id().withSuffix("/" + slot.getSerializedName()),
        modifier.amount(),
        modifier.operation());
  }

  /** What the attribute comes to for someone with this base who has only this item. */
  public static double value(ItemStack stack, Holder<Attribute> attribute, double base) {
    double best = base;
    for (EquipmentSlot slot : EquipmentSlot.VALUES) {
      AttributeInstance instance = new AttributeInstance(attribute, changed -> {});
      instance.setBaseValue(base);
      stack.forEachModifier(
          slot,
          (changed, modifier) -> {
            if (changed.equals(attribute)) {
              instance.addOrUpdateTransientModifier(modifier);
            }
          });
      best = Math.max(best, instance.getValue());
    }
    return best;
  }

  /**
   * Two items made into one keep the higher level. The game writes the durability it read from them
   * onto the result, which already counts their levels, so the result gets their own one instead.
   */
  public static void merge(ItemStack result, ItemStack first, ItemStack second) {
    result.set(
        DataComponents.MAX_DAMAGE,
        Math.max(
            first.getOrDefault(DataComponents.MAX_DAMAGE, 0),
            second.getOrDefault(DataComponents.MAX_DAMAGE, 0)));
    keepHigher(result, first, second);
  }

  public static void keepHigher(ItemStack result, ItemStack first, ItemStack second) {
    int level = Math.max(of(first), of(second));
    if (level > 1) {
      set(result, level);
    }
  }
}
