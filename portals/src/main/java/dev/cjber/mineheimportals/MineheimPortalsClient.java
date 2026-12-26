package dev.cjber.mineheimportals;

import dev.cjber.mineheimportals.client.PortalNameScreen;
import dev.cjber.mineheimportals.client.WoodenPortalRenderer;
import dev.cjber.mineheimportals.network.OpenPortalScreenPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** Client side: the naming screen and the name written on the top beam. */
public final class MineheimPortalsClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    ClientPlayNetworking.registerGlobalReceiver(
        OpenPortalScreenPayload.TYPE,
        (payload, context) ->
            context
                .client()
                .execute(() ->
                    context
                        .client()
                        .setScreen(new PortalNameScreen(payload.pos(), payload.name()))));
    BlockEntityRenderers.register(MineheimPortals.WOODEN_PORTAL_ENTITY, WoodenPortalRenderer::new);
  }
}
