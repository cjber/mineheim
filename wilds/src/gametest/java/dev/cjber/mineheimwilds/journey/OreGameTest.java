package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Which pickaxe digs which ore, and that the way through all of them is always open. */
public final class OreGameTest {
  private static final BlockPos ORE = new BlockPos(2, 2, 2);

  /** Each ore with how many bosses have to fall before its pickaxe can be made. */
  private static final Map<Block, Integer> ORES = new LinkedHashMap<>();

  private static final Map<Item, Integer> TOOLS = new LinkedHashMap<>();

  static {
    ORES.put(Blocks.STONE, 0);
    ORES.put(Blocks.COAL_ORE, 0);
    ORES.put(Blocks.DEEPSLATE_COAL_ORE, 0);
    ORES.put(Blocks.COPPER_ORE, 1);
    ORES.put(Blocks.DEEPSLATE_COPPER_ORE, 1);
    ORES.put(Blocks.IRON_ORE, 2);
    ORES.put(Blocks.DEEPSLATE_IRON_ORE, 2);
    ORES.put(Blocks.GOLD_ORE, 3);
    ORES.put(Blocks.DEEPSLATE_GOLD_ORE, 3);
    ORES.put(Blocks.NETHER_GOLD_ORE, 3);
    ORES.put(Blocks.EMERALD_ORE, 3);
    ORES.put(Blocks.DEEPSLATE_EMERALD_ORE, 3);
    ORES.put(Blocks.DIAMOND_ORE, 4);
    ORES.put(Blocks.DEEPSLATE_DIAMOND_ORE, 4);
    ORES.put(Blocks.REDSTONE_ORE, 4);
    ORES.put(Blocks.DEEPSLATE_REDSTONE_ORE, 4);
    ORES.put(Blocks.LAPIS_ORE, 4);
    ORES.put(Blocks.DEEPSLATE_LAPIS_ORE, 4);

    TOOLS.put(Items.WOODEN_PICKAXE, 0);
    TOOLS.put(Items.STONE_PICKAXE, 0);
    TOOLS.put(Items.COPPER_PICKAXE, 0);
    TOOLS.put(Items.GOLDEN_PICKAXE, 0);
    TOOLS.put(Items.IRON_PICKAXE, 0);
    TOOLS.put(Items.DIAMOND_PICKAXE, 0);
    TOOLS.put(Pickaxes.ANTLER, 1);
    TOOLS.put(Pickaxes.ROOTED, 2);
    TOOLS.put(Pickaxes.BOG_IRON, 3);
    TOOLS.put(Pickaxes.FROST, 4);
  }

  @GameTest
  public void eachPickaxeDigsItsOwnOresAndAllBefore(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, ORE.west());
    BlockPos pos = helper.absolutePos(ORE);
    TOOLS.forEach((tool, reach) ->
        ORES.forEach((ore, needed) -> {
          helper.setBlock(ORE, ore);
          player.setItemInHand(InteractionHand.MAIN_HAND, tool.getDefaultInstance());
          player.gameMode.destroyBlock(pos);
          List<?> drops = helper.getEntities(EntityType.ITEM, ORE, 3);
          helper.assertValueEqual(
              !drops.isEmpty(),
              reach >= needed,
              tool.getDescriptionId() + " gets something from " + ore.getDescriptionId());
          helper.killAllEntitiesOfClass(ItemEntity.class);
        }));
    player.leave();
    helper.succeed();
  }

  @GameTest
  public void anExplosionBreaksAGatedOreButDropsNothingOfIt(GameTestHelper helper) {
    BlockPos blast = ORE.above(2);
    helper.setBlock(blast.west(), Blocks.COPPER_ORE);
    helper.setBlock(blast.east(), Blocks.COAL_ORE);
    Vec3 middle = Vec3.atCenterOf(helper.absolutePos(blast));
    helper
        .getLevel()
        .explode(null, middle.x, middle.y, middle.z, 2, Level.ExplosionInteraction.TNT);
    helper.assertBlockPresent(Blocks.AIR, blast.west());
    helper.assertBlockPresent(Blocks.AIR, blast.east());
    helper.assertItemEntityPresent(Items.COAL, blast, 4);
    helper.assertItemEntityNotPresent(Items.RAW_COPPER, blast, 4);
    helper.succeed();
  }

  @GameTest
  public void aWeakPickaxeIsToldWhatTheOreNeeds(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, ORE.west());
    helper.setBlock(ORE, Blocks.COPPER_ORE);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
    hit(helper, player);
    helper.assertValueEqual(player.told(), "ore.mineheim_wilds.needs", "the action bar");
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Pickaxes.ANTLER));
    hit(helper, player);
    helper.assertValueEqual(player.told(), "nothing", "the action bar with the right pickaxe");
    player.leave();
    helper.succeed();
  }

  private static void hit(GameTestHelper helper, TestPlayer player) {
    player.gameMode.handleBlockBreakAction(
        helper.absolutePos(ORE),
        Action.START_DESTROY_BLOCK,
        Direction.WEST,
        helper.getLevel().getMaxY(),
        0);
  }

  /**
   * Starts with what anyone finds in the first woods and works out all that can be dug, crafted,
   * smelted and forged, with one more boss beaten each time. A boss is only beaten once its
   * offering can be had, so a missing step anywhere would stop the climb.
   */
  @GameTest
  public void eachBossOpensTheWayToTheNextAndNoFurther(GameTestHelper helper) {
    Set<Item> items =
        new HashSet<>(
            Set.of(
                Items.OAK_LOG,
                Items.COBBLESTONE,
                Items.COAL,
                Items.FLINT,
                Items.STRING,
                Items.LEATHER));
    Boss[] bosses = Boss.values();
    for (int beaten = 0; beaten <= bosses.length; beaten++) {
      gather(helper.getLevel(), helper.absolutePos(ORE), items);
      helper.assertTrue(items.contains(Items.SHIELD), "no shield to meet the first boss with");
      for (Boss boss : bosses) {
        helper.assertValueEqual(
            items.contains(Offering.of(boss).item()),
            boss.ordinal() <= beaten,
            boss.id() + "'s offering with " + beaten + " bosses beaten");
      }
      if (beaten < bosses.length) {
        items.add(bosses[beaten].spoil());
      }
    }
    Pickaxes.ALL.forEach(
        pickaxe -> helper.assertTrue(items.contains(pickaxe), pickaxe.getDescriptionId()));
    helper.succeed();
  }

  private static void gather(ServerLevel level, BlockPos pos, Set<Item> items) {
    int before;
    do {
      before = items.size();
      List<ItemStack> held = items.stream().map(Item::getDefaultInstance).toList();
      for (ItemStack tool : held) {
        if (tool.has(DataComponents.TOOL)) {
          for (Block ore : ORES.keySet()) {
            BlockState state = ore.defaultBlockState();
            if (tool.isCorrectToolForDrops(state)) {
              Block.getDrops(state, level, pos, null, null, tool)
                  .forEach(drop -> items.add(drop.getItem()));
            }
          }
        }
      }
      ContextMap context = SlotDisplayContext.fromLevel(level);
      for (RecipeHolder<?> recipe : level.getServer().getRecipeManager().getRecipes()) {
        if (canMake(recipe.value(), items, held)) {
          recipe
              .value()
              .display()
              .forEach(display ->
                  display
                      .result()
                      .resolveForStacks(context)
                      .forEach(result -> items.add(result.getItem())));
        }
      }
    } while (items.size() > before);
  }

  private static boolean canMake(Recipe<?> recipe, Set<Item> items, List<ItemStack> held) {
    if (recipe.getType() == RecipeType.SMITHING && !items.contains(Items.SMITHING_TABLE)
        || recipe.getType() == RecipeType.SMELTING && !items.contains(Items.FURNACE)) {
      return false;
    }
    PlacementInfo needs = recipe.placementInfo();
    return !needs.isImpossibleToPlace()
        && needs.ingredients().stream().allMatch(needed -> held.stream().anyMatch(needed));
  }
}
