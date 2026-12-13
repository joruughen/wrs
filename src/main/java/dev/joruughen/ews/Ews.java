package dev.joruughen.ews;

import com.mojang.logging.LogUtils;
import dev.joruughen.ews.atributos.Atributos;
import dev.joruughen.ews.data.DataLoaderEvent;
import dev.joruughen.ews.network.DataSyncPacket;
import dev.joruughen.ews.network.IconosDamagePacket;
import dev.joruughen.ews.network.PreferenciasDebugPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;

import java.util.Optional;

@Mod(Ews.MODID)
public class Ews {

    public static final String MODID = "ews";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final String PROTOCOL_VERSION = "1.2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public Ews() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        modEventBus.addListener(this::commonSetup);

        MinecraftForge.EVENT_BUS.register(this);

        Atributos.register(modEventBus);
        MinecraftForge.EVENT_BUS.register(DataLoaderEvent.class);

        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ConfigCliente.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        CHANNEL.registerMessage(0, DataSyncPacket.class, DataSyncPacket::encode, DataSyncPacket::decode, DataSyncPacket::handle);
        CHANNEL.registerMessage(1, IconosDamagePacket.class, IconosDamagePacket::encode, IconosDamagePacket::decode, IconosDamagePacket::handle);
        CHANNEL.registerMessage(2, PreferenciasDebugPacket.class, PreferenciasDebugPacket::encode, PreferenciasDebugPacket::decode,
                PreferenciasDebugPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
        }
    }
}
