package dev.cjber.noportalore.gametest;

import dev.cjber.noportalore.EntryTracker;
import dev.cjber.noportalore.PortalRule;
import dev.cjber.noportalore.mixin.AbstractHorseAccessor;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.PortalShape;

/** Calls the real Entity#canUsePortal, so the mixin is part of every assertion. */
public final class PortalRuleGameTest {
  private static final BlockPos SPOT = new BlockPos(1, 1, 1);

  private static Player survivalWith(GameTestHelper helper, ItemStack stack) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    player.getInventory().setItem(4, stack);
    return player;
  }

  private static void assertBlocked(GameTestHelper helper, Entity entity, String what) {
    helper.assertFalse(entity.canUsePortal(false), what + " should not be able to use a portal");
  }

  private static void assertAllowed(GameTestHelper helper, Entity entity, String what) {
    helper.assertTrue(entity.canUsePortal(false), what + " should be able to use a portal");
  }

  private static ItemStack shulkerHolding(ItemStack... inside) {
    ItemStack box = new ItemStack(Items.SHULKER_BOX);
    box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inside)));
    return box;
  }

  private static ItemStack bundleHolding(Item... inside) {
    ItemStack bundle = new ItemStack(Items.BUNDLE);
    bundle.set(
        DataComponents.BUNDLE_CONTENTS,
        new BundleContents(java.util.Arrays.stream(inside).map(ItemStackTemplate::new).toList()));
    return bundle;
  }

  @GameTest
  public void playerWithIronIngotIsBlocked(GameTestHelper helper) {
    assertBlocked(helper, survivalWith(helper, new ItemStack(Items.IRON_INGOT)), "A player");
    helper.succeed();
  }

  @GameTest
  public void playerWithoutMetalPasses(GameTestHelper helper) {
    assertAllowed(helper, survivalWith(helper, new ItemStack(Items.COBBLESTONE, 64)), "A player");
    helper.succeed();
  }

  @GameTest
  public void armourOffhandAndCursorCount(GameTestHelper helper) {
    Player armoured = helper.makeMockPlayer(GameType.SURVIVAL);
    armoured.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLD_BLOCK));
    assertBlocked(helper, armoured, "A player wearing a gold block");
    Player offhand = helper.makeMockPlayer(GameType.SURVIVAL);
    offhand.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.COPPER_INGOT));
    assertBlocked(helper, offhand, "A player with copper in the offhand");
    Player cursor = helper.makeMockPlayer(GameType.SURVIVAL);
    cursor.containerMenu.setCarried(new ItemStack(Items.RAW_GOLD));
    assertBlocked(helper, cursor, "A player carrying raw gold on the cursor");
    helper.succeed();
  }

  @GameTest
  public void shulkerBoxHoldingRawIronBlocksBlocks(GameTestHelper helper) {
    ItemStack box =
        shulkerHolding(new ItemStack(Items.COBBLESTONE), new ItemStack(Items.RAW_IRON_BLOCK));
    assertBlocked(helper, survivalWith(helper, box), "A player with a loaded shulker box");
    assertAllowed(
        helper,
        survivalWith(helper, shulkerHolding(new ItemStack(Items.COBBLESTONE))),
        "A player with a harmless shulker box");
    helper.succeed();
  }

  @GameTest
  public void nestedShulkerAndBundleCount(GameTestHelper helper) {
    ItemStack nested = shulkerHolding(bundleHolding(Items.DIRT, Items.IRON_NUGGET));
    assertBlocked(helper, survivalWith(helper, nested), "A player with a bundle in a shulker box");
    helper.succeed();
  }

  @GameTest
  public void bundleHoldingGoldNuggetBlocks(GameTestHelper helper) {
    assertBlocked(
        helper,
        survivalWith(helper, bundleHolding(Items.GOLD_NUGGET)),
        "A player with a bundle of gold nuggets");
    assertAllowed(
        helper, survivalWith(helper, bundleHolding(Items.DIRT)), "A player with a bundle of dirt");
    helper.succeed();
  }

  @GameTest
  public void netherAndGemMaterialsDoNotBlock(GameTestHelper helper) {
    Item[] free = {
      Items.NETHERITE_INGOT,
      Items.NETHERITE_SCRAP,
      Items.NETHERITE_BLOCK,
      Items.ANCIENT_DEBRIS,
      Items.NETHER_QUARTZ_ORE,
      Items.NETHER_GOLD_ORE,
      Items.DIAMOND,
      Items.DIAMOND_ORE,
      Items.EMERALD,
      Items.LAPIS_ORE,
      Items.REDSTONE_ORE,
      Items.COAL_ORE,
    };
    for (Item item : free) {
      assertAllowed(helper, survivalWith(helper, new ItemStack(item)), "A player with " + item);
    }
    helper.succeed();
  }

  @GameTest
  public void everyOreVariantBlocks(GameTestHelper helper) {
    Item[] restricted = {
      Items.IRON_ORE,
      Items.DEEPSLATE_IRON_ORE,
      Items.COPPER_ORE,
      Items.DEEPSLATE_COPPER_ORE,
      Items.GOLD_ORE,
      Items.DEEPSLATE_GOLD_ORE,
      Items.RAW_IRON,
      Items.RAW_COPPER,
      Items.RAW_GOLD,
      Items.RAW_IRON_BLOCK,
      Items.RAW_COPPER_BLOCK,
      Items.RAW_GOLD_BLOCK,
      Items.IRON_INGOT,
      Items.COPPER_INGOT,
      Items.GOLD_INGOT,
      Items.IRON_NUGGET,
      Items.COPPER_NUGGET,
      Items.GOLD_NUGGET,
      Items.IRON_BLOCK,
      Items.GOLD_BLOCK,
      Items.COPPER_BLOCK,
      Items.EXPOSED_COPPER,
      Items.WEATHERED_COPPER,
      Items.OXIDIZED_COPPER,
      Items.WAXED_COPPER_BLOCK,
      Items.WAXED_EXPOSED_COPPER,
      Items.WAXED_WEATHERED_COPPER,
      Items.WAXED_OXIDIZED_COPPER,
    };
    for (Item item : restricted) {
      helper.assertTrue(
          PortalRule.isRestricted(new ItemStack(item)), item + " should be portal restricted");
    }
    helper.succeed();
  }

  @GameTest
  public void itemEntities(GameTestHelper helper) {
    ItemEntity copper = helper.spawnItem(Items.RAW_COPPER, SPOT);
    ItemEntity stone = helper.spawnItem(Items.COBBLESTONE, SPOT);
    assertBlocked(helper, copper, "Raw copper");
    assertAllowed(helper, stone, "Cobblestone");
    helper.succeed();
  }

  @GameTest
  public void chestMinecartWithIronOre(GameTestHelper helper) {
    var loaded = helper.spawn(EntityType.CHEST_MINECART, SPOT);
    ((Container) loaded).setItem(3, new ItemStack(Items.IRON_ORE));
    var empty = helper.spawn(EntityType.CHEST_MINECART, SPOT.east());
    assertBlocked(helper, loaded, "A chest minecart with iron ore");
    assertAllowed(helper, empty, "An empty chest minecart");
    var hopper = helper.spawn(EntityType.HOPPER_MINECART, SPOT.south());
    ((Container) hopper).setItem(0, new ItemStack(Items.GOLD_INGOT));
    assertBlocked(helper, hopper, "A hopper minecart with a gold ingot");
    helper.succeed();
  }

  @GameTest
  public void chestBoatWithCopper(GameTestHelper helper) {
    var boat = helper.spawn(EntityType.OAK_CHEST_BOAT, SPOT);
    ((Container) boat).setItem(0, new ItemStack(Items.COPPER_BLOCK));
    assertBlocked(helper, boat, "A chest boat with copper");
    helper.succeed();
  }

  @GameTest
  public void riderCarryingIronBlocksTheBoat(GameTestHelper helper) {
    Boat boat = helper.spawn(EntityType.OAK_BOAT, SPOT);
    assertAllowed(helper, boat, "An empty boat");
    Player rider = survivalWith(helper, new ItemStack(Items.IRON_BLOCK));
    helper.assertTrue(rider.startRiding(boat, true, false), "The player should board the boat");
    assertBlocked(helper, boat, "A boat carrying a rider with iron");
    helper.succeed();
  }

  @GameTest
  public void riderOfRiderBlocksTheVehicle(GameTestHelper helper) {
    Boat boat = helper.spawn(EntityType.OAK_BOAT, SPOT);
    Zombie zombie = helper.spawn(EntityType.ZOMBIE, SPOT);
    helper.assertTrue(zombie.startRiding(boat, true, false), "The zombie should board the boat");
    assertAllowed(helper, boat, "A boat carrying an empty zombie");
    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_INGOT));
    assertBlocked(helper, boat, "A boat carrying a zombie holding iron");
    helper.succeed();
  }

  @GameTest
  public void creativePlayerMayCarryMetal(GameTestHelper helper) {
    Player creative = helper.makeMockPlayer(GameType.CREATIVE);
    creative.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT));
    assertAllowed(helper, creative, "A creative player with iron");
    Player spectator = helper.makeMockPlayer(GameType.SPECTATOR);
    spectator.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT));
    assertAllowed(helper, spectator, "A spectator with iron");
    helper.succeed();
  }

  @GameTest
  public void mobEquipmentAndInventories(GameTestHelper helper)
      throws ReflectiveOperationException {
    Zombie zombie = helper.spawn(EntityType.ZOMBIE, SPOT);
    assertAllowed(helper, zombie, "A bare zombie");
    zombie.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLD_INGOT));
    assertBlocked(helper, zombie, "A zombie wearing gold");

    Villager villager = helper.spawn(EntityType.VILLAGER, SPOT);
    villager.getInventory().addItem(new ItemStack(Items.IRON_INGOT));
    assertBlocked(helper, villager, "A villager carrying iron");

    Donkey donkey = helper.spawn(EntityType.DONKEY, SPOT);
    donkey.setChest(true);
    // Equipping a chest in play rebuilds the inventory to the chested size; setChest alone does
    // not.
    var createInventory = AbstractHorse.class.getDeclaredMethod("createInventory");
    createInventory.setAccessible(true);
    createInventory.invoke(donkey);
    assertAllowed(helper, donkey, "A donkey with an empty chest");
    ((AbstractHorseAccessor) donkey)
        .noportalore$inventory()
        .setItem(5, new ItemStack(Items.RAW_IRON));
    assertBlocked(helper, donkey, "A donkey with raw iron in its chest");
    helper.succeed();
  }

  @GameTest
  public void tagIsDataDrivenAndExcludesNetherMaterials(GameTestHelper helper) {
    helper.assertTrue(
        new ItemStack(Items.IRON_NUGGET).is(PortalRule.PORTAL_RESTRICTED),
        "The tag should resolve from the data pack");
    helper.assertFalse(
        new ItemStack(Items.ANCIENT_DEBRIS).is(PortalRule.PORTAL_RESTRICTED),
        "Ancient debris should not be in the tag");
    helper.succeed();
  }

  @GameTest
  public void entryTrackerNoticesOnlyNewEntries(GameTestHelper helper) {
    EntryTracker tracker = new EntryTracker();
    UUID id = UUID.randomUUID();
    helper.assertTrue(tracker.firstBlockedTick(id, 100), "The first blocked tick is an entry");
    helper.assertFalse(tracker.firstBlockedTick(id, 100), "The same tick is not a new entry");
    helper.assertFalse(tracker.firstBlockedTick(id, 101), "Consecutive ticks are one entry");
    helper.assertFalse(tracker.firstBlockedTick(id, 102), "Consecutive ticks are one entry");
    helper.assertTrue(tracker.firstBlockedTick(id, 110), "Returning after a gap is a new entry");
    tracker.forget(id);
    helper.assertTrue(tracker.firstBlockedTick(id, 111), "A forgotten player starts afresh");
    helper.succeed();
  }

  /**
   * A real nether portal: a restricted and a harmless item entity share the frame. Only the
   * harmless one leaves for the Nether.
   */
  @GameTest(maxTicks = 600)
  public void netherPortalTeleportsOnlyUnrestrictedItems(GameTestHelper helper) {
    for (int x = 0; x <= 3; x++) {
      for (int y = 0; y <= 4; y++) {
        if (x == 0 || x == 3 || y == 0 || y == 4) {
          helper.setBlock(new BlockPos(x, 1 + y, 3), Blocks.OBSIDIAN);
        }
      }
    }
    PortalShape shape =
        PortalShape.findEmptyPortalShape(
                helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 3)), Direction.Axis.X)
            .orElseThrow();
    shape.createPortalBlocks(helper.getLevel());
    ItemEntity iron = helper.spawnItem(Items.IRON_INGOT, 1.5f, 2.2f, 3.5f);
    ItemEntity stone = helper.spawnItem(Items.COBBLESTONE, 2.5f, 2.2f, 3.5f);
    helper.succeedWhen(() -> {
      helper.assertTrue(stone.isRemoved(), "The cobblestone should have gone to the Nether");
      helper.assertFalse(iron.isRemoved(), "The iron ingot should still be in the overworld");
    });
  }
}
