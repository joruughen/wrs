package dev.joruughen.ews.cliente;

import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.Ews;
import dev.joruughen.ews.network.PreferenciasDebugPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le avisa al servidor qué mensajes de debug querés ver: al entrar al mundo y cuando cambia la config. */
@Mod.EventBusSubscriber(modid = Ews.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SincronizarDebug {

    private SincronizarDebug() {
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        enviar();
    }

    /** Llamado al recargar la config (puede ser desde otro hilo). */
    public static void alRecargarConfig() {
        Minecraft.getInstance().execute(SincronizarDebug::enviar);
    }

    private static void enviar() {
        ClientPacketListener conexion = Minecraft.getInstance().getConnection();
        // Solo si el servidor tiene el mod (en uno sin EWS no hay a quién avisarle)
        if (conexion == null || !Ews.CHANNEL.isRemotePresent(conexion.getConnection())) return;
        Ews.CHANNEL.sendToServer(new PreferenciasDebugPacket(ConfigCliente.debugDamage, ConfigCliente.debugInfo));
    }
}
