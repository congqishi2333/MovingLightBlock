package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.MovingLightBlockMod;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Supplies client resource packs that point at Lux Companion's existing model folders. */
@EventBusSubscriber(modid = MovingLightBlockMod.MODID,
        bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientPackSetup {
    private ClientPackSetup() {
    }

    @SubscribeEvent
    public static void addPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addRepositorySource(consumer -> {
            for (GeckoModelManager.ModelInfo info : GeckoModelManager.scan()) {
                CustomModelPack pack = new CustomModelPack(info.id(), info.root());
                Pack created = Pack.readMetaAndCreate(
                        pack.location(),
                        CustomModelPack.fixedResources(pack),
                        PackType.CLIENT_RESOURCES,
                        CustomModelPack.selection());
                if (created != null) {
                    consumer.accept(created);
                }
            }
        });
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new ResourceManagerReloadListener() {
            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                GeckoModelManager.scan();
                GeckoCubeRenderer.invalidate();
                ModelManager.refresh();
            }
        });
    }
}
