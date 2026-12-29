package dev.cjber.mineheimfixes;

import com.coolerpromc.experienceskills.config.ModGeneralConfig;
import com.github.theredbrain.blockingoverhaul.BlockingOverhaul;
import com.github.theredbrain.blockingoverhaul.component.type.ParriesAttacksDataComponent;
import java.util.Optional;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ShieldItem;

public final class MineheimFixes implements ModInitializer {
  @Override
  public void onInitialize() {
    PayloadTypeRegistry.clientboundPlay().register(SkillRules.TYPE, SkillRules.CODEC);
    // Experience Skills keeps these settings on the server, so the Skills screen is told them.
    ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
      if (ServerPlayNetworking.canSend(listener, SkillRules.TYPE)) {
        sender.sendPacket(
            new SkillRules(
                ModGeneralConfig.TRANSFER_ENABLED.get(),
                ModGeneralConfig.TRANSFER_EFFICIENCY.get(),
                ModGeneralConfig.BOTTLING_ENABLED.get(),
                ModGeneralConfig.BOTTLE_XP.get()));
      }
    });
    if (FabricLoader.getInstance().isModLoaded("blockingoverhaul")) {
      shieldsParry();
    }
  }

  /** Blocking Overhaul gives no item its parry. How long one lasts and does is in its config. */
  private static void shieldsParry() {
    ParriesAttacksDataComponent parry =
        new ParriesAttacksDataComponent(
            true,
            // Counted twice, a parried hit would leave its damage to the next one.
            false,
            Optional.of(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.MACE_SMASH_GROUND)));
    DefaultItemComponentEvents.MODIFY.register(context ->
        context.modify(
            item -> item instanceof ShieldItem,
            (components, item) -> components.set(BlockingOverhaul.PARRIES_ATTACKS, parry)));
  }
}
