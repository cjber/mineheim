package dev.cjber.mineheimsmithy.gametest;

import com.mojang.authlib.GameProfile;
import dev.cjber.mineheimsmithy.ItemLevel;
import dev.cjber.mineheimsmithy.MineheimSmithy;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What a level gives in play, and that it outlives everything else done to an item. */
public final class ItemLevelGameTest {
  private static final int IRON_DURABILITY = 250;

  private static ItemStack sword(int level) {
    return ItemLevel.set(new ItemStack(Items.IRON_SWORD), level);
  }

  /** The level is right and its durability was added to the item's own one exactly once. */
  private static void assertSword(GameTestHelper helper, ItemStack sword, int level) {
    helper.assertTrue(sword.is(Items.IRON_SWORD), "there is a sword");
    helper.assertValueEqual(ItemLevel.of(sword), level, "level");
    helper.assertValueEqual(
        sword.getMaxDamage(), IRON_DURABILITY + IRON_DURABILITY * (level - 1) / 4, "durability");
  }

  private static void near(GameTestHelper helper, double value, double expected, String name) {
    helper.assertTrue(
        Math.abs(value - expected) < 0.01, name + " is " + value + ", not " + expected);
  }

  @GameTest
  public void eachLevelAddsAQuarterOfTheDurability(GameTestHelper helper) {
    assertSword(helper, new ItemStack(Items.IRON_SWORD), 1);
    helper.assertValueEqual(sword(2).getMaxDamage(), 312, "durability at level 2");
    helper.assertValueEqual(sword(4).getMaxDamage(), 437, "durability at level 4");
    helper.succeed();
  }

  @GameTest
  public void aHolderHitsHarderAndLosesItWithTheSword(GameTestHelper helper) {
    Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    helper
        .startSequence()
        .thenIdle(2)
        .thenExecute(() -> {
          double plain = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
          zombie.setItemSlot(EquipmentSlot.MAINHAND, sword(4));
          helper.runAfterDelay(
              2,
              () -> {
                double better = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
                near(helper, better / plain, 1.24, "the gain at level 4");
                zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
              });
        })
        .thenIdle(5)
        .thenExecute(() ->
            near(
                helper,
                zombie.getAttributeValue(Attributes.ATTACK_DAMAGE),
                zombie.getAttributeBaseValue(Attributes.ATTACK_DAMAGE),
                "damage with empty hands"))
        .thenSucceed();
  }

  @GameTest
  public void armourPiecesAndShieldsAddUp(GameTestHelper helper) {
    Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
    double bare = zombie.getAttributeValue(Attributes.ARMOR);
    zombie.setItemSlot(EquipmentSlot.CHEST, ItemLevel.set(new ItemStack(Items.IRON_CHESTPLATE), 3));
    zombie.setItemSlot(EquipmentSlot.LEGS, ItemLevel.set(new ItemStack(Items.IRON_LEGGINGS), 3));
    zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemLevel.set(new ItemStack(Items.SHIELD), 4));
    zombie.setItemSlot(EquipmentSlot.OFFHAND, ItemLevel.set(new ItemStack(Items.SHIELD), 4));
    helper
        .startSequence()
        .thenIdle(2)
        .thenExecute(() -> {
          near(
              helper,
              zombie.getAttributeValue(Attributes.ARMOR) - bare,
              6 + 5 + 1 + 1 + 1.5 + 1.5,
              "armour from two pieces and two shields");
          zombie.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
          zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        })
        .thenIdle(2)
        .thenExecute(() ->
            near(
                helper,
                zombie.getAttributeValue(Attributes.ARMOR) - bare,
                6 + 1 + 1.5,
                "armour once one of each is off"))
        .thenSucceed();
  }

  @GameTest
  public void anArrowHitsHarderFromABetterBow(GameTestHelper helper) {
    // 2 damage at 3 blocks a tick, rounded up as the game does: 6, and 7.4 at level 4.
    compareHits(
        helper,
        level ->
            new Arrow(
                helper.getLevel(),
                0,
                0,
                0,
                new ItemStack(Items.ARROW),
                ItemLevel.set(new ItemStack(Items.BOW), level)),
        6,
        8);
  }

  @GameTest
  public void aThrownTridentHitsHarder(GameTestHelper helper) {
    compareHits(
        helper,
        level ->
            new ThrownTrident(
                helper.getLevel(), 0, 0, 0, ItemLevel.set(new ItemStack(Items.TRIDENT), level)),
        8,
        9.92);
  }

  private static void compareHits(
      GameTestHelper helper, Function<Integer, AbstractArrow> shot, double plain, double best) {
    IronGolem first = shoot(helper, shot.apply(1), 1);
    IronGolem second = shoot(helper, shot.apply(4), 6);
    helper.runAfterDelay(
        5,
        () -> {
          near(helper, first.getMaxHealth() - first.getHealth(), plain, "damage at level 1");
          near(helper, second.getMaxHealth() - second.getHealth(), best, "damage at level 4");
          helper.succeed();
        });
  }

  private static IronGolem shoot(GameTestHelper helper, AbstractArrow shot, int row) {
    IronGolem golem = target(helper, row);
    shot.setPos(golem.position().add(-1.5, 1, 0));
    shot.setDeltaMovement(3, 0, 0);
    helper.getLevel().addFreshEntity(shot);
    return golem;
  }

  private static IronGolem target(GameTestHelper helper, int row) {
    IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new Vec3(4.5, 1, row));
    golem.setNoGravity(true);
    return golem;
  }

  @GameTest
  public void aChargingSpearHitsHarder(GameTestHelper helper) {
    double plain = charge(helper, 1, 1);
    helper.assertTrue(plain > 1, "a plain charge hurts, by " + plain);
    near(helper, charge(helper, 4, 6) / plain, 1.24, "the gain at level 4");
    helper.succeed();
  }

  private static double charge(GameTestHelper helper, int level, int row) {
    IronGolem golem = target(helper, row);
    ServerPlayer player =
        FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rider"));
    player.setPos(golem.position().add(-3, 0, 0));
    player.setYRot(-90);
    player.setYHeadRot(-90);
    player.setKnownMovement(new Vec3(0.6, 0, 0));
    ItemStack spear = ItemLevel.set(new ItemStack(Items.IRON_SPEAR), level);
    player.setItemInHand(InteractionHand.MAIN_HAND, spear);
    player.startUsingItem(InteractionHand.MAIN_HAND);
    spear
        .get(DataComponents.KINETIC_WEAPON)
        .damageEntities(spear, spear.getUseDuration(player) - 20, player, EquipmentSlot.MAINHAND);
    return golem.getMaxHealth() - golem.getHealth();
  }

  @GameTest
  public void anEnchantedAndRenamedSwordKeepsItsLevel(GameTestHelper helper) {
    ItemStack sword = sword(3);
    sword.enchant(
        helper
            .getLevel()
            .registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.SHARPNESS),
        2);
    AnvilMenu anvil = anvil(helper, sword, ItemStack.EMPTY);
    anvil.setItemName("Frostbite");
    ItemStack renamed = result(anvil);
    helper.assertTrue(renamed.isEnchanted(), "the enchantment is kept");
    assertSword(helper, renamed, 3);
    helper.succeed();
  }

  @GameTest
  public void anAnvilRepairKeepsTheLevel(GameTestHelper helper) {
    ItemStack worn = sword(3);
    worn.setDamageValue(300);
    ItemStack repaired = result(anvil(helper, worn, new ItemStack(Items.IRON_INGOT)));
    assertSword(helper, repaired, 3);
    helper.assertValueEqual(repaired.getDamageValue(), 300 - 375 / 4, "damage left");
    helper.succeed();
  }

  @GameTest
  public void twoSwordsMadeOneKeepTheHigherLevel(GameTestHelper helper) {
    ItemStack plain = new ItemStack(Items.IRON_SWORD);
    plain.setDamageValue(200);
    ItemStack better = sword(4);
    better.setDamageValue(400);

    ItemStack combined = result(anvil(helper, plain, better));
    assertSword(helper, combined, 4);
    // 50 and 37 uses left, and 12 percent of 437.
    helper.assertValueEqual(combined.getDamageValue(), 437 - 50 - 37 - 52, "damage left");

    GrindstoneMenu grindstone =
        new GrindstoneMenu(1, player(helper).getInventory(), ContainerLevelAccess.NULL);
    grindstone.getSlot(0).set(plain.copy());
    grindstone.getSlot(1).set(better.copy());
    ItemStack ground = result(grindstone);
    assertSword(helper, ground, 4);
    // 50 and 37 uses left, and 5 percent of 437.
    helper.assertValueEqual(ground.getDamageValue(), 437 - 50 - 37 - 21, "damage left");

    CraftingInput grid = CraftingInput.of(2, 1, List.of(plain, better));
    Level level = helper.getLevel();
    ItemStack crafted =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, grid, level)
            .orElseThrow()
            .value()
            .assemble(grid);
    assertSword(helper, crafted, 4);
    helper.succeed();
  }

  @GameTest
  public void mergingPlainSwordsAddsNoLevel(GameTestHelper helper) {
    ItemStack worn = new ItemStack(Items.IRON_SWORD);
    worn.setDamageValue(200);
    ItemStack merged = result(anvil(helper, worn, worn.copy()));
    assertSword(helper, merged, 1);
    helper.assertFalse(merged.has(MineheimSmithy.LEVEL), "no level is written on a plain sword");
    helper.succeed();
  }

  @GameTest
  public void combinedBooksGetNoDurability(GameTestHelper helper) {
    ItemStack book =
        EnchantmentHelper.createBook(
            new EnchantmentInstance(
                helper
                    .getLevel()
                    .registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.SHARPNESS),
                1));
    ItemStack combined = result(anvil(helper, book, book));
    helper.assertTrue(combined.is(Items.ENCHANTED_BOOK), "the books combine");
    helper.assertFalse(combined.has(DataComponents.DAMAGE), "a book has no damage");
    helper.succeed();
  }

  @GameTest
  public void theSmithingTableKeepsTheLevel(GameTestHelper helper) {
    SmithingRecipeInput input =
        new SmithingRecipeInput(
            new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE),
            ItemLevel.set(new ItemStack(Items.DIAMOND_SWORD), 3),
            new ItemStack(Items.NETHERITE_INGOT));
    Level level = helper.getLevel();
    ItemStack made =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(RecipeType.SMITHING, input, level)
            .orElseThrow()
            .value()
            .assemble(input);
    helper.assertTrue(made.is(Items.NETHERITE_SWORD), "it is netherite now");
    helper.assertValueEqual(ItemLevel.of(made), 3, "level");
    helper.assertValueEqual(made.getMaxDamage(), 2031 * 3 / 2, "durability of netherite");
    helper.succeed();
  }

  private static Player player(GameTestHelper helper) {
    return helper.makeMockPlayer(GameType.SURVIVAL);
  }

  private static AnvilMenu anvil(GameTestHelper helper, ItemStack item, ItemStack addition) {
    AnvilMenu menu = new AnvilMenu(1, player(helper).getInventory(), ContainerLevelAccess.NULL);
    menu.getSlot(0).set(item.copy());
    menu.getSlot(1).set(addition.copy());
    return menu;
  }

  private static ItemStack result(AbstractContainerMenu menu) {
    return menu.getSlot(2).getItem();
  }
}
