package dev.cjber.mineheimsmithy.gametest;

import com.mojang.authlib.GameProfile;
import dev.cjber.mineheimsmithy.ForgeMenu;
import dev.cjber.mineheimsmithy.ItemLevel;
import dev.cjber.mineheimsmithy.MineheimSmithy;
import dev.cjber.mineheimsmithy.UpgradeCost;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The forge as a player uses it: what goes in, what it costs, and that nothing is lost. */
public final class ForgeGameTest {
  private static final BlockPos SPOT = new BlockPos(1, 1, 1);
  private static final int WORKPIECE = 0;

  private static Player player(GameTestHelper helper) {
    Player player = FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "smith"));
    Vec3 beside = helper.absoluteVec(new Vec3(2.5, 1, 1.5));
    player.setPos(beside);
    return player;
  }

  private static ForgeMenu open(GameTestHelper helper, Player player) {
    helper.setBlock(SPOT, MineheimSmithy.FORGE);
    return openPlaced(helper, player);
  }

  private static ForgeMenu openPlaced(GameTestHelper helper, Player player) {
    BlockPos pos = helper.absolutePos(SPOT);
    return (ForgeMenu)
        helper
            .getLevel()
            .getBlockState(pos)
            .getMenuProvider(helper.getLevel(), pos)
            .createMenu(1, player.getInventory(), player);
  }

  private static ForgeMenu openWith(GameTestHelper helper, Player player, ItemStack workpiece) {
    ForgeMenu menu = open(helper, player);
    menu.getSlot(WORKPIECE).set(workpiece);
    return menu;
  }

  private static int count(Player player, Item item) {
    return player.getInventory().countItem(item);
  }

  @GameTest
  public void anUpgradeTakesItsCostAndRaisesTheLevel(GameTestHelper helper) {
    Player player = player(helper);
    player.getInventory().setItem(3, new ItemStack(Items.IRON_INGOT));
    player.getInventory().setItem(20, new ItemStack(Items.IRON_INGOT, 5));
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_SWORD));
    helper.assertTrue(menu.clickMenuButton(player, 2), "level 2 is sold");
    helper.assertValueEqual(ItemLevel.of(menu.workpiece()), 2, "level");
    helper.assertValueEqual(count(player, Items.IRON_INGOT), 4, "ingots left from two stacks");
    helper.assertTrue(menu.clickMenuButton(player, 3), "level 3 is sold");
    helper.assertValueEqual(ItemLevel.of(menu.workpiece()), 3, "level");
    helper.assertValueEqual(count(player, Items.IRON_INGOT), 0, "ingots left after level 3");
    helper.succeed();
  }

  @GameTest
  public void tooLittleMaterialBuysNothing(GameTestHelper helper) {
    Player player = player(helper);
    player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT));
    player.getInventory().setItem(1, new ItemStack(Items.GOLD_INGOT, 64));
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_CHESTPLATE));
    helper.assertFalse(menu.clickMenuButton(player, 2), "one ingot of two is refused");
    helper.assertValueEqual(ItemLevel.of(menu.workpiece()), 1, "level");
    helper.assertValueEqual(count(player, Items.IRON_INGOT), 1, "ingots");
    helper.succeed();
  }

  /** The client can send a second click before it hears what the first one bought. */
  @GameTest
  public void aSecondClickOnTheSameLevelIsNotCharged(GameTestHelper helper) {
    Player player = player(helper);
    player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 64));
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.DIAMOND_PICKAXE));
    menu.clickMenuButton(player, 2);
    helper.assertFalse(menu.clickMenuButton(player, 2), "the repeated click is refused");
    helper.assertFalse(menu.clickMenuButton(player, 4), "a level cannot be skipped");
    helper.assertValueEqual(ItemLevel.of(menu.workpiece()), 2, "level");
    helper.assertValueEqual(count(player, Items.DIAMOND), 62, "diamonds");
    helper.succeed();
  }

  @GameTest
  public void withNoBossDropsInTheGameTheLastLevelTakesMoreMaterial(GameTestHelper helper) {
    Player player = player(helper);
    player.getInventory().setItem(0, new ItemStack(Items.COPPER_INGOT, 11));
    ForgeMenu menu = openWith(helper, player, ItemLevel.set(new ItemStack(Items.COPPER_SPEAR), 3));
    helper.assertFalse(menu.clickMenuButton(player, 4), "11 of 12 is refused");
    player.getInventory().setItem(1, new ItemStack(Items.COPPER_INGOT));
    helper.assertTrue(menu.clickMenuButton(player, 4), "12 is enough");
    helper.assertValueEqual(count(player, Items.COPPER_INGOT), 0, "copper left");
    helper.assertFalse(menu.clickMenuButton(player, 5), "there is no level 5");
    helper.succeed();
  }

  @GameTest
  public void aBossDropIsTakenWithTheMaterialOrNothingIs(GameTestHelper helper) {
    UpgradeCost cost = new UpgradeCost(only(Items.IRON_INGOT), 6, only(Items.NETHER_STAR));
    Player player = player(helper);
    player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 8));
    helper.assertFalse(cost.pay(player.getInventory()), "no boss drop, no upgrade");
    player.getInventory().setItem(1, new ItemStack(Items.NETHER_STAR, 2));
    helper.assertTrue(cost.pay(player.getInventory()), "both are held");
    helper.assertValueEqual(count(player, Items.IRON_INGOT), 2, "ingots left");
    helper.assertValueEqual(count(player, Items.NETHER_STAR), 1, "boss drops left");
    helper.assertFalse(cost.pay(player.getInventory()), "too few ingots");
    helper.assertValueEqual(count(player, Items.NETHER_STAR), 1, "the boss drop is kept");
    helper.succeed();
  }

  private static HolderSet<Item> only(Item item) {
    return HolderSet.direct(BuiltInRegistries.ITEM.wrapAsHolder(item));
  }

  @GameTest
  public void repairIsFreeAndKeepsTheLevel(GameTestHelper helper) {
    Player player = player(helper);
    ItemStack axe = ItemLevel.set(new ItemStack(Items.STONE_AXE), 3);
    axe.setDamageValue(axe.getMaxDamage() - 1);
    ForgeMenu menu = openWith(helper, player, axe);
    helper.assertTrue(menu.clickMenuButton(player, ForgeMenu.REPAIR), "it repairs");
    helper.assertValueEqual(menu.workpiece().getDamageValue(), 0, "damage");
    helper.assertValueEqual(ItemLevel.of(menu.workpiece()), 3, "level");
    helper.assertFalse(menu.clickMenuButton(player, ForgeMenu.REPAIR), "a whole item is left");
    helper.succeed();
  }

  @GameTest
  public void creativeUpgradesAreFree(GameTestHelper helper) {
    Player player = player(helper);
    player.getAbilities().instabuild = true;
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_HELMET));
    helper.assertTrue(menu.clickMenuButton(player, 2), "creative needs no iron");
    helper.succeed();
  }

  @GameTest
  public void everyKindOfGearCanBeUpgraded(GameTestHelper helper) {
    Stream.of(
            Items.WOODEN_SWORD,
            Items.STONE_PICKAXE,
            Items.COPPER_AXE,
            Items.IRON_SHOVEL,
            Items.GOLDEN_HOE,
            Items.DIAMOND_SPEAR,
            Items.NETHERITE_SWORD,
            Items.LEATHER_BOOTS,
            Items.COPPER_HELMET,
            Items.DIAMOND_CHESTPLATE,
            Items.SHIELD,
            Items.BOW,
            Items.CROSSBOW,
            Items.TRIDENT,
            Items.MACE)
        .forEach(item ->
            helper.assertTrue(
                UpgradeCost.next(new ItemStack(item)).isPresent(), item + " can be upgraded"));
    helper.succeed();
  }

  @GameTest
  public void otherThingsThatWearOutAreOnlyRepaired(GameTestHelper helper) {
    Player player = player(helper);
    player.getAbilities().instabuild = true;
    for (Item item :
        List.of(
            Items.SHEARS, Items.FISHING_ROD, Items.FLINT_AND_STEEL, Items.BRUSH, Items.ELYTRA)) {
      ItemStack worn = new ItemStack(item);
      worn.setDamageValue(5);
      ForgeMenu menu = openWith(helper, player, worn);
      helper.assertTrue(menu.getSlot(WORKPIECE).mayPlace(worn), item + " goes in");
      helper.assertFalse(menu.clickMenuButton(player, 2), item + " is not upgraded");
      helper.assertTrue(menu.clickMenuButton(player, ForgeMenu.REPAIR), item + " is repaired");
      helper.assertValueEqual(menu.workpiece().getDamageValue(), 0, item + " damage");
    }
    helper.assertFalse(
        open(helper, player).getSlot(WORKPIECE).mayPlace(new ItemStack(Items.DIRT)), "dirt");
    helper.succeed();
  }

  @GameTest
  public void weaponsWithoutARepairMaterialHaveOneHere(GameTestHelper helper) {
    for (List<Item> pair :
        List.of(
            List.of(Items.BOW, Items.STRING),
            List.of(Items.CROSSBOW, Items.STRING),
            List.of(Items.TRIDENT, Items.PRISMARINE_CRYSTALS))) {
      Player player = player(helper);
      player.getInventory().setItem(0, new ItemStack(pair.get(1), 2));
      ForgeMenu menu = openWith(helper, player, new ItemStack(pair.get(0)));
      helper.assertTrue(menu.clickMenuButton(player, 2), pair + " upgrades");
    }
    helper.succeed();
  }

  @GameTest
  public void shiftClickMovesOneItemInAndOut(GameTestHelper helper) {
    Player player = player(helper);
    player.getInventory().setItem(9, new ItemStack(Items.IRON_SWORD));
    player.getInventory().setItem(10, new ItemStack(Items.IRON_AXE));
    player.getInventory().setItem(11, new ItemStack(Items.DIRT, 64));
    ForgeMenu menu = open(helper, player);
    // The first inventory slot in the menu is the player's slot 9.
    for (int slot = 1; slot <= 3; slot++) {
      menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, player);
    }
    helper.assertTrue(menu.workpiece().is(Items.IRON_SWORD), "the sword went in and stayed");
    helper.assertValueEqual(count(player, Items.IRON_AXE), 1, "axes in the inventory");
    helper.assertValueEqual(count(player, Items.DIRT), 64, "dirt in the inventory");
    menu.clicked(WORKPIECE, 0, ContainerInput.QUICK_MOVE, player);
    helper.assertTrue(menu.workpiece().isEmpty(), "the forge is empty");
    helper.assertValueEqual(count(player, Items.IRON_SWORD), 1, "swords in the inventory");
    helper.succeed();
  }

  @GameTest
  public void shiftClickIntoAFullInventoryLeavesTheItem(GameTestHelper helper) {
    Player player = player(helper);
    fill(player);
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_SWORD));
    menu.clicked(WORKPIECE, 0, ContainerInput.QUICK_MOVE, player);
    helper.assertTrue(menu.workpiece().is(Items.IRON_SWORD), "the sword stays in the forge");
    helper.succeed();
  }

  /** Only a component can make gear stack; the slot still takes a single one. */
  @GameTest
  public void aHeldStackLeavesAllButOneInHand(GameTestHelper helper) {
    Player player = player(helper);
    ForgeMenu menu = open(helper, player);
    menu.setCarried(new ItemStack(Items.IRON_SWORD, 3));
    menu.clicked(WORKPIECE, 0, ContainerInput.PICKUP, player);
    helper.assertValueEqual(menu.workpiece().getCount(), 1, "swords in the forge");
    helper.assertValueEqual(menu.getCarried().getCount(), 2, "swords in hand");
    menu.setCarried(new ItemStack(Items.DIRT, 5));
    menu.clicked(WORKPIECE, 0, ContainerInput.PICKUP, player);
    helper.assertTrue(menu.workpiece().is(Items.IRON_SWORD), "dirt does not go in");
    helper.assertValueEqual(menu.getCarried().getCount(), 5, "dirt in hand");
    helper.succeed();
  }

  @GameTest
  public void closingGivesTheItemBack(GameTestHelper helper) {
    Player player = player(helper);
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_SWORD));
    menu.removed(player);
    helper.assertValueEqual(count(player, Items.IRON_SWORD), 1, "swords");
    helper.assertTrue(menu.workpiece().isEmpty(), "no second sword stays behind");
    helper.succeed();
  }

  @GameTest
  public void closingWithAFullInventoryDropsTheItem(GameTestHelper helper) {
    Player player = player(helper);
    fill(player);
    openWith(helper, player, new ItemStack(Items.IRON_SWORD)).removed(player);
    helper.assertItemEntityCountIs(Items.IRON_SWORD, SPOT, 4, 1);
    helper.succeed();
  }

  private static void fill(Player player) {
    for (int slot = 0; slot < 36; slot++) {
      player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
    }
    player.getInventory().setItem(40, new ItemStack(Items.DIRT, 64));
  }

  @GameTest
  public void breakingTheForgeEndsItsScreenAndReturnsTheItem(GameTestHelper helper) {
    Player player = player(helper);
    ForgeMenu menu = openWith(helper, player, new ItemStack(Items.IRON_SWORD));
    helper.assertTrue(menu.stillValid(player), "the forge can be used");
    helper.setBlock(SPOT, Blocks.AIR);
    helper.assertFalse(menu.stillValid(player), "a broken forge cannot");
    menu.removed(player);
    helper.assertValueEqual(count(player, Items.IRON_SWORD), 1, "swords");
    helper.succeed();
  }

  @GameTest
  public void twoPlayersWorkAtOneForgeApart(GameTestHelper helper) {
    Player first = player(helper);
    Player second = player(helper);
    second.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 2));
    ForgeMenu one = openWith(helper, first, new ItemStack(Items.IRON_SWORD));
    ForgeMenu two = openPlaced(helper, second);
    helper.assertTrue(two.workpiece().isEmpty(), "the other player's sword is not shared");
    two.getSlot(WORKPIECE).set(new ItemStack(Items.IRON_AXE));
    helper.assertTrue(two.clickMenuButton(second, 2), "the second player upgrades");
    helper.assertFalse(one.clickMenuButton(first, 2), "the first cannot spend their iron");
    one.removed(first);
    two.removed(second);
    helper.assertValueEqual(count(first, Items.IRON_SWORD), 1, "swords of the first");
    helper.assertValueEqual(count(second, Items.IRON_AXE), 1, "axes of the second");
    helper.succeed();
  }

  @GameTest
  public void copperLogsAndStoneMakeAForge(GameTestHelper helper) {
    ItemStack copper = new ItemStack(Items.COPPER_INGOT);
    ItemStack log = new ItemStack(Items.SPRUCE_LOG);
    ItemStack stone = new ItemStack(Items.COBBLESTONE);
    CraftingInput grid =
        CraftingInput.of(
            3, 3, List.of(copper, copper, copper, log, stone, log, stone, stone, stone));
    Level level = helper.getLevel();
    ItemStack made =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, grid, level)
            .map(recipe -> recipe.value().assemble(grid))
            .orElse(ItemStack.EMPTY);
    helper.assertTrue(made.is(MineheimSmithy.FORGE.asItem()), "the recipe makes a forge");
    helper.succeed();
  }
}
