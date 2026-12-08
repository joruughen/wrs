package dev.joruughen.ews.cliente.hud;

import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.Ews;
import dev.joruughen.ews.network.IconosDamagePacket;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Íconos de los elementos del daño que recibe el jugador: suben a la derecha de la hotbar y se desvanecen.
 * Todo se mide en unidades de GUI escalada, así que respeta el tamaño de GUI elegido, y se ancla a la
 * hotbar (no al borde de la pantalla) para quedar cerca de ella en cualquier relación de aspecto.
 */
@Mod.EventBusSubscriber(modid = Ews.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HudDamageElemental {

    /** Ticks entre los íconos de un mismo golpe, para que no salgan encimados. */
    private static final int SEPARACION = 4;
    /** Si el mismo ícono salió hace estos ticks o menos, late en vez de repetirse. */
    private static final int VENTANA_FUSION = 3;
    private static final int MAX_ICONOS = 12;
    /** Tamaño base de un ícono, en px de GUI (antes del modificador por resistencia y la escala de la config). */
    private static final float TAMANO = 12 * 1.3f;
    /** Cuánto se corre el centro del carril a la derecha de lo que ocupa la hotbar, en px de GUI. */
    private static final float CORRIMIENTO = 12;
    /** Hasta cuánto se aparta un ícono del centro del carril al nacer, a cada lado, en px de GUI (menos si no entra). */
    private static final float DISPERSION = 24;

    private static final List<IconoFlotante> iconos = new ArrayList<>();
    private static final List<Pendiente> pendientes = new ArrayList<>();
    private static final RandomSource random = RandomSource.create();

    private static long tick;
    private static float sentido = 1f;

    private record Pendiente(IconosDamagePacket.Entrada entrada, long salida) {
    }

    private HudDamageElemental() {
    }

    /** Llamado desde el paquete (hilo principal del cliente). Las entradas ya vienen ordenadas de mayor a menor daño. */
    public static void agregar(List<IconosDamagePacket.Entrada> entradas) {
        if (!ConfigCliente.mostrarRecibido) return;
        for (int i = 0; i < entradas.size(); i++) {
            pendientes.add(new Pendiente(entradas.get(i), tick + (long) i * SEPARACION));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            limpiar();
            return;
        }
        if (mc.isPaused()) return;

        tick++;
        iconos.forEach(icono -> icono.edad++);
        iconos.removeIf(IconoFlotante::muerto);

        Iterator<Pendiente> it = pendientes.iterator();
        while (it.hasNext()) {
            Pendiente pendiente = it.next();
            if (pendiente.salida() > tick) continue;
            it.remove();
            lanzar(pendiente.entrada());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        limpiar();
    }

    private static void limpiar() {
        iconos.clear();
        pendientes.clear();
    }

    private static void lanzar(IconosDamagePacket.Entrada entrada) {
        for (IconoFlotante icono : iconos) {
            if (icono.icono == entrada.icono() && icono.edad <= VENTANA_FUSION) {
                icono.pulso();
                return;
            }
        }

        boolean conEfectividad = ConfigCliente.efectividadRecibido;
        IconosDamagePacket.Efectividad efectividad = conEfectividad
                ? entrada.efectividad() : IconosDamagePacket.Efectividad.NORMAL;
        float modificador = conEfectividad ? IconoFlotante.modificadorResistencia(entrada.resistencia()) : 1f;
        // Lado alternado y posición aleatoria dentro de ese lado: dos íconos seguidos no nacen ni ondulan igual
        sentido = -sentido;
        float desplazamiento = sentido * (0.15f + 0.85f * random.nextFloat());
        iconos.add(new IconoFlotante(entrada.icono(), entrada.fraccion(), efectividad, modificador,
                random.nextFloat() * Mth.TWO_PI, sentido, desplazamiento));
        if (iconos.size() > MAX_ICONOS) iconos.remove(0);
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int ancho, int alto) {
        if (iconos.isEmpty() || !ConfigCliente.mostrarRecibido) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Lo que vanilla dibuja a la derecha de la hotbar: el offhand si el brazo principal es el izquierdo,
        // si no el indicador de ataque cuando está en modo hotbar
        int reserva;
        if (mc.player.getMainArm() == HumanoidArm.LEFT) reserva = 29;
        else if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) reserva = 24;
        else reserva = 4;

        float tamano = TAMANO * ConfigCliente.escalaRecibido;
        float sway = 2;
        // Lo que ocupa un ícono a cada lado de su posición (con su pop y oscilación)
        float margen = tamano * 0.9f + sway + 2;
        // Zona donde pueden estar los centros de los íconos: desde la hotbar hasta el borde derecho de la pantalla
        float izquierda = ancho / 2f + 91 + reserva + margen;
        float derecha = ancho - margen;
        float dispersion = Math.min(DISPERSION, Math.max(0, (derecha - izquierda) / 2));
        float centro = Math.min(izquierda + dispersion + CORRIMIENTO, derecha - dispersion);

        float y0 = alto - 6;
        float recorrido = Mth.clamp(alto * 0.18f, 35, 60);

        for (IconoFlotante icono : iconos) {
            icono.render(g, partialTick, centro, dispersion, y0, recorrido, sway, tamano);
        }
    }

    @Mod.EventBusSubscriber(modid = Ews.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registro {
        private Registro() {
        }

        @SubscribeEvent
        public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "damage_elemental", HudDamageElemental::render);
        }
    }
}
