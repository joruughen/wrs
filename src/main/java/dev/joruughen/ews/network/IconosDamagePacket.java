package dev.joruughen.ews.network;

import dev.joruughen.ews.Ews;
import dev.joruughen.ews.cliente.hud.HudDamageElemental;
import dev.joruughen.ews.cliente.hud.HudDamageHecho;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Elementos de un golpe, para que el cliente los muestre flotando: a la víctima (si es jugador) junto a la hotbar,
 * y al jugador que pegó sobre el mob golpeado.
 */
public class IconosDamagePacket {

    /** Valor de {@link Entrada#icono()} para el daño neutral; los demás son el ordinal del Elemento. */
    public static final byte NEUTRAL = -1;

    public enum Efectividad {
        NORMAL, DEBILIDAD, RESISTIDO, INMUNE;

        /** Según la resistencia de la víctima a ese elemento. */
        public static Efectividad de(double resistencia) {
            if (resistencia >= 100) return INMUNE;
            if (resistencia > 0) return RESISTIDO;
            if (resistencia < 0) return DEBILIDAD;
            return NORMAL;
        }
    }

    /** @param fraccion daño de ese elemento / daño original del golpe (puede pasar de 1 con debilidades) */
    /**
     * @param resistencia resistencia de la víctima a ese elemento (0 para el neutral), para escalar el ícono del
     *                    daño recibido según cuánto lo resistís
     */
    public record Entrada(byte icono, float fraccion, Efectividad efectividad, float resistencia) {
    }

    /** Valor de {@link #objetivo} cuando el golpe lo recibió el propio jugador. */
    private static final int RECIBIDO = -1;

    /** Id de la entidad golpeada por el jugador, o {@link #RECIBIDO}. */
    private final int objetivo;
    private final List<Entrada> entradas;

    public IconosDamagePacket(int objetivo, List<Entrada> entradas) {
        this.objetivo = objetivo;
        this.entradas = entradas;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(objetivo);
        buffer.writeCollection(entradas, (buf, entrada) -> {
            buf.writeByte(entrada.icono());
            buf.writeFloat(entrada.fraccion());
            buf.writeEnum(entrada.efectividad());
            buf.writeFloat(entrada.resistencia());
        });
    }

    public static IconosDamagePacket decode(FriendlyByteBuf buffer) {
        int objetivo = buffer.readVarInt();
        List<Entrada> entradas = buffer.readList(buf ->
                new Entrada(buf.readByte(), buf.readFloat(), buf.readEnum(Efectividad.class), buf.readFloat()));
        return new IconosDamagePacket(objetivo, entradas);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                    if (objetivo == RECIBIDO) HudDamageElemental.agregar(entradas);
                    else HudDamageHecho.agregar(objetivo, entradas);
                }));
        ctx.get().setPacketHandled(true);
    }

    /**
     * Envía los elementos del golpe a la víctima, si es un jugador, y al jugador que lo causó (el dueño del
     * proyectil, si lo hay), si no se golpeó a sí mismo.
     */
    public static void enviar(LivingEntity victima, @Nullable Entity causante, List<Entrada> entradas) {
        if (entradas.isEmpty()) return;
        if (victima instanceof ServerPlayer jugador) {
            Ews.CHANNEL.send(PacketDistributor.PLAYER.with(() -> jugador), new IconosDamagePacket(RECIBIDO, entradas));
        }
        if (causante instanceof ServerPlayer jugador && causante != victima) {
            Ews.CHANNEL.send(PacketDistributor.PLAYER.with(() -> jugador), new IconosDamagePacket(victima.getId(), entradas));
        }
    }
}
