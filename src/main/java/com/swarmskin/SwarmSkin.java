package com.swarmskin;

import com.swarmskin.client.ClientEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafml.FMLJavaModLoadingContext;
import net.minecraftforge.fml.network.FMLNetworkConstants;
import org.apache.commons.lang3.tuple.Pair;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod(SwarmSkin.MODID)
public class SwarmSkin {
    public static final String MODID = "swarmskin";

    /** Estados que conoce el servidor (fuente de verdad). */
    public static final Map<UUID, State> SERVER = new ConcurrentHashMap<>();
    /** Estados que conoce el cliente (lo que se dibuja). */
    public static final Map<UUID, State> CLIENT = new ConcurrentHashMap<>();
    /** true si el servidor al que estamos conectados tambien tiene el mod. */
    public static volatile boolean serverPresent = false;

    public SwarmSkin() {
        // Permite que clientes sin el mod entren a un servidor con el mod.
        ModLoadingContext.get().registerExtensionPoint(ExtensionPoint.DISPLAYTEST,
                () -> Pair.of(() -> FMLNetworkConstants.IGNORESERVERONLY, (a, b) -> true));

        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(this::common);
        bus.addListener(this::client);

        MinecraftForge.EVENT_BUS.register(new CommonEvents());
        MinecraftForge.EVENT_BUS.register(new ServerEvents());
    }

    private void common(FMLCommonSetupEvent e) {
        e.enqueueWork(Net::register);
    }

    private void client(FMLClientSetupEvent e) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientEvents::init);
    }

    /** Estado del jugador en el lado (cliente o servidor) donde se llama; puede ser null. */
    public static State get(PlayerEntity p) {
        if (p == null || p.level == null) {
            return null;
        }
        return (p.level.isClientSide ? CLIENT : SERVER).get(p.getUUID());
    }
}
