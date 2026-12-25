package dev.cjber.mineheimsmithy;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * One player's view of a forge: a slot for the item being worked on and the player's inventory. The
 * slot belongs to the open screen, not the block, so two players can work at one forge.
 */
public final class ForgeMenu extends AbstractContainerMenu {
  /** The button that repairs. Any other id is the level the player asked to upgrade to. */
  public static final int REPAIR = 1;

  public static final int INVENTORY_Y = 114;
  private static final int INVENTORY_START = 1;
  private static final int HOTBAR_START = 28;
  private static final int END = 37;

  private final ContainerLevelAccess access;
  private final Container workpiece = new SimpleContainer(1);

  public ForgeMenu(int containerId, Inventory inventory) {
    this(containerId, inventory, ContainerLevelAccess.NULL);
  }

  ForgeMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
    super(MineheimSmithy.FORGE_MENU, containerId);
    this.access = access;
    addSlot(
        new Slot(workpiece, 0, 17, 32) {
          @Override
          public boolean mayPlace(ItemStack stack) {
            return UpgradeCost.accepts(stack);
          }

          @Override
          public int getMaxStackSize() {
            return 1;
          }
        });
    addStandardInventorySlots(inventory, 8, INVENTORY_Y);
  }

  public ItemStack workpiece() {
    return workpiece.getItem(0);
  }

  @Override
  public boolean clickMenuButton(Player player, int button) {
    ItemStack stack = workpiece();
    if (!UpgradeCost.accepts(stack)) {
      return false;
    }
    return button == REPAIR ? repair(stack) : upgrade(player, stack, button);
  }

  private boolean repair(ItemStack stack) {
    if (!stack.isDamaged()) {
      return false;
    }
    stack.setDamageValue(0);
    finish(SoundEvents.ANVIL_USE);
    return true;
  }

  private boolean upgrade(Player player, ItemStack stack, int level) {
    // A second click sent before the first one's result was seen still names the level it bought.
    if (level != ItemLevel.of(stack) + 1
        || !UpgradeCost.next(stack).map(cost -> cost.pay(player.getInventory())).orElse(false)) {
      return false;
    }
    ItemLevel.set(stack, level);
    finish(SoundEvents.SMITHING_TABLE_USE);
    return true;
  }

  private void finish(SoundEvent sound) {
    workpiece.setChanged();
    access.execute((level, pos) -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 1, 1));
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    Slot slot = slots.get(index);
    ItemStack stack = slot.getItem();
    ItemStack before = stack.copy();
    boolean moved;
    if (index < INVENTORY_START) {
      moved = moveItemStackTo(stack, INVENTORY_START, END, true);
    } else if (workpiece().isEmpty() && UpgradeCost.accepts(stack)) {
      moved = moveItemStackTo(stack, 0, INVENTORY_START, false);
    } else if (index < HOTBAR_START) {
      moved = moveItemStackTo(stack, HOTBAR_START, END, false);
    } else {
      moved = moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false);
    }
    if (!moved) {
      return ItemStack.EMPTY;
    }
    if (stack.isEmpty()) {
      slot.setByPlayer(ItemStack.EMPTY);
    } else {
      slot.setChanged();
    }
    return before;
  }

  @Override
  public void removed(Player player) {
    super.removed(player);
    access.execute((level, pos) -> clearContainer(player, workpiece));
  }

  @Override
  public boolean stillValid(Player player) {
    return stillValid(access, player, MineheimSmithy.FORGE);
  }
}
