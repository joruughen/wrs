package dev.joruughen.ews.network;

import dev.joruughen.ews.eventos.PreferenciasDebug;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Cliente → servidor: qué mensajes de debug quiere ver el jugador ({@code [debug]} de su ews-client.toml). Se
 * manda al entrar al mundo y cada vez que cambia la config.
 */
public record PreferenciasDebugPacket(boolean damage, boolean info) {

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(damage);
        buffer.writeBoolean(info);
    }

    public static PreferenciasDebugPacket decode(FriendlyByteBuf buffer) {
        return new PreferenciasDebugPacket(buffer.readBoolean(), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer jugador = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (jugador != null) PreferenciasDebug.guardar(jugador, damage, info);
        });
        ctx.get().setPacketHandled(true);
    }
}
