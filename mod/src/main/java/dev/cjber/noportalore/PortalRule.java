package dev.cjber.noportalore;

import dev.cjber.noportalore.mixin.AbstractHorseAccessor;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

/** The rule itself: which entities may not use portals, and the notice a blocked player sees. */
public final class PortalRule {
  public static final TagKey<Item> PORTAL_RESTRICTED =
      TagKey.create(
          Registries.ITEM,
          Identifier.fromNamespaceAndPath(NoPortalOre.MOD_ID, "portal_restricted"));

  public static final String BLOCKED_KEY = "message." + NoPortalOre.MOD_ID + ".blocked";

  private static final EntryTracker ENTRIES = new EntryTracker();

  private PortalRule() {}

  /** True when the entity, or anything it carries or any passenger carries, is restricted. */
  public static boolean isRestricted(Entity entity) {
    return carriedStacks(entity).anyMatch(PortalRule::isRestricted)
        || entity.getPassengers().stream().anyMatch(PortalRule::isRestricted);
  }

  /** True when the stack, or anything nested in it as a container or bundle, is restricted. */
  public static boolean isRestricted(ItemStack stack) {
    if (stack.isEmpty()) {
      return false;
    }
    if (stack.is(PORTAL_RESTRICTED)) {
      return true;
    }
    ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
    if (contents != null && contents.nonEmptyItemCopyStream().anyMatch(PortalRule::isRestricted)) {
      return true;
    }
    BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
    return bundle != null && bundle.itemCopyStream().anyMatch(PortalRule::isRestricted);
  }

  /** Every stack the entity itself holds, not counting its passengers. */
  private static Stream<ItemStack> carriedStacks(Entity entity) {
    Stream<ItemStack> stacks = Stream.empty();
    if (entity instanceof ItemEntity item) {
      stacks = Stream.concat(stacks, Stream.of(item.getItem()));
    }
    if (entity instanceof Player player) {
      if (player.isCreative() || player.isSpectator()) {
        return Stream.empty();
      }
      stacks = Stream.concat(stacks, contents(player.getInventory()));
      stacks = Stream.concat(stacks, Stream.of(player.containerMenu.getCarried()));
    } else if (entity instanceof LivingEntity living) {
      stacks = Stream.concat(stacks, EquipmentSlot.VALUES.stream().map(living::getItemBySlot));
    }
    if (entity instanceof Container container) {
      stacks = Stream.concat(stacks, contents(container));
    }
    if (entity instanceof AbstractHorse horse) {
      stacks =
          Stream.concat(stacks, contents(((AbstractHorseAccessor) horse).noportalore$inventory()));
    }
    if (entity instanceof InventoryCarrier carrier) {
      stacks = Stream.concat(stacks, contents(carrier.getInventory()));
    }
    return stacks;
  }

  private static Stream<ItemStack> contents(Container container) {
    return IntStream.range(0, container.getContainerSize()).mapToObj(container::getItem);
  }

  /**
   * Tells the players affected that a portal refused them, once per entry. Passengers are told too:
   * a boat is held back by what its rider carries.
   */
  public static void notifyBlocked(Entity entity) {
    if (entity.level().isClientSide()) {
      return;
    }
    long now = entity.level().getGameTime();
    if (entity instanceof ServerPlayer player && ENTRIES.firstBlockedTick(player.getUUID(), now)) {
      player.sendSystemMessage(Component.translatable(BLOCKED_KEY), true);
    }
    entity.getPassengers().forEach(PortalRule::notifyBlocked);
  }

  public static void forget(ServerPlayer player) {
    ENTRIES.forget(player.getUUID());
  }
}
