package dev.joruughen.ews.eventos;

import dev.joruughen.ews.Ews;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Qué mensajes de debug quiere ver cada jugador conectado. Lo elige cada uno en su config del cliente y lo
 * manda con {@link dev.joruughen.ews.network.PreferenciasDebugPacket}; sin aviso, no ve ninguno.
 */
@Mod.EventBusSubscriber(modid = Ews.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PreferenciasDebug {

    private record Preferencias(boolean damage, boolean info) {
    }

    private static final Map<UUID, Preferencias> JUGADORES = new ConcurrentHashMap<>();

    private PreferenciasDebug() {
    }

    public static void guardar(ServerPlayer jugador, boolean damage, boolean info) {
        if (damage || info) JUGADORES.put(jugador.getUUID(), new Preferencias(damage, info));
        else JUGADORES.remove(jugador.getUUID());
    }

    /** Si quiere ver el cálculo de cada golpe (daño inicial, por elemento y final). */
    public static boolean damage(ServerPlayer jugador) {
        Preferencias preferencias = JUGADORES.get(jugador.getUUID());
        return preferencias != null && preferencias.damage();
    }

    /** Si quiere ver los datos de cada golpe (damage type, atacante/objetivo, perfiles y reglas). */
    public static boolean info(ServerPlayer jugador) {
        Preferencias preferencias = JUGADORES.get(jugador.getUUID());
        return preferencias != null && preferencias.info();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        JUGADORES.remove(event.getEntity().getUUID());
    }
}
