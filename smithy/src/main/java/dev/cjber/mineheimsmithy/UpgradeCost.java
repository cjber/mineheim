package dev.cjber.mineheimsmithy;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Repairable;

/** What the next level costs: some of the item's own material, and for the last one a boss drop. */
public record UpgradeCost(HolderSet<Item> material, int count, HolderSet<Item> master) {
  public static final TagKey<Item> MASTER_MATERIAL = tag("master_material");

  /** Weapons the game gives no repair material. */
  private static final TagKey<Item> STRUNG = tag("strung");

  private static final TagKey<Item> SEA_FORGED = tag("sea_forged");

  private static final int PER_STEP = 2;
  private static final int LAST_WITHOUT_MASTER = 12;

  private static TagKey<Item> tag(String name) {
    return TagKey.create(Registries.ITEM, MineheimSmithy.id(name));
  }

  /** Whether the forge takes the item: it wears out, gains from a level and has a material. */
  public static boolean accepts(ItemStack stack) {
    return stack.isDamageableItem() && ItemLevel.canGrow(stack) && material(stack).size() > 0;
  }

  /** The cost of the next level, or nothing at the highest. */
  public static Optional<UpgradeCost> next(ItemStack stack) {
    int level = ItemLevel.of(stack);
    if (level == ItemLevel.MAX) {
      return Optional.empty();
    }
    HolderSet<Item> master =
        level + 1 == ItemLevel.MAX ? tagged(MASTER_MATERIAL) : HolderSet.empty();
    boolean lastWithoutMaster = level + 1 == ItemLevel.MAX && master.size() == 0;
    return Optional.of(
        new UpgradeCost(
            material(stack), lastWithoutMaster ? LAST_WITHOUT_MASTER : PER_STEP * level, master));
  }

  private static HolderSet<Item> material(ItemStack stack) {
    Repairable repairable = stack.get(DataComponents.REPAIRABLE);
    if (repairable != null && repairable.items().size() > 0) {
      return repairable.items();
    }
    if (stack.is(STRUNG)) {
      return tagged(ConventionalItemTags.STRINGS);
    }
    return stack.is(SEA_FORGED) ? tagged(ConventionalItemTags.PRISMARINE_GEMS) : HolderSet.empty();
  }

  private static HolderSet<Item> tagged(TagKey<Item> tag) {
    return BuiltInRegistries.ITEM
        .get(tag)
        .<HolderSet<Item>>map(set -> set)
        .orElse(HolderSet.empty());
  }

  public static int held(Inventory inventory, HolderSet<Item> items) {
    return inventory.getNonEquipmentItems().stream()
        .filter(stack -> stack.is(items))
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  public boolean canPay(Inventory inventory) {
    return inventory.player.hasInfiniteMaterials()
        || takeFrom(inventory.getNonEquipmentItems().stream().map(ItemStack::copy).toList());
  }

  /** Takes the whole cost, or nothing and returns false. */
  public boolean pay(Inventory inventory) {
    if (!canPay(inventory)) {
      return false;
    }
    if (!inventory.player.hasInfiniteMaterials()) {
      takeFrom(inventory.getNonEquipmentItems());
      inventory.setChanged();
    }
    return true;
  }

  private boolean takeFrom(List<ItemStack> stacks) {
    return (master.size() == 0 || take(stacks, stack -> stack.is(master), 1))
        && take(stacks, stack -> stack.is(material), count);
  }

  private static boolean take(List<ItemStack> stacks, Predicate<ItemStack> wanted, int count) {
    int left = count;
    for (ItemStack stack : stacks) {
      if (left > 0 && wanted.test(stack)) {
        int taken = Math.min(left, stack.getCount());
        stack.shrink(taken);
        left -= taken;
      }
    }
    return left == 0;
  }
}
