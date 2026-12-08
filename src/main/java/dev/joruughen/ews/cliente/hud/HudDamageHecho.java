package dev.joruughen.ews.cliente.hud;

import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.Ews;
import dev.joruughen.ews.network.IconosDamagePacket;
import dev.joruughen.ews.network.IconosDamagePacket.Efectividad;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Íconos de los elementos del daño que hace el jugador, sobre el mob golpeado (como los números de daño de
 * Genshin Impact). Cada golpe queda anclado al punto del mundo donde estaba el centro de la hitbox del mob, que se proyecta
 * a la pantalla en cada frame y se dibuja en la capa del HUD: así se ve por delante de bloques y entidades, y
 * se achica con la distancia como una partícula (con un mínimo, para que de lejos se siga leyendo). Suben en línea recta y se desvanecen.
 */
@Mod.EventBusSubscriber(modid = Ews.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HudDamageHecho {

    private static final int VIDA = 18;
    private static final int DURACION_PULSO = 4;
    /** Si el mismo ícono salió sobre el mismo mob hace estos ticks o menos, late en vez de repetirse. */
    private static final int VENTANA_FUSION = 3;
    private static final int MAX_ICONOS = 40;
    /** Cuánto sube un ícono en toda su vida, en px de GUI. */
    private static final float SUBIDA = 22;
    /**
     * Distancia (en bloques) a la que el ícono tiene su tamaño de config. Más lejos se achica en proporción, como
     * una partícula del mundo, hasta {@link #ESCALA_MIN} para seguir leyéndose; más cerca crece hasta {@link #ESCALA_MAX}.
     */
    private static final float DISTANCIA_REFERENCIA = 5;
    private static final float ESCALA_MIN = 0.3f;
    private static final float ESCALA_MAX = 1.5f;
    /**
     * Alto de pantalla, en px de GUI, para el que están pensados los tamaños de arriba: 1080p con escala de GUI
     * 4 (la automática). El HUD se escala para ocupar siempre la misma proporción de la ventana, sin importar
     * la escala de GUI elegida: el ícono está sobre el mundo, no es parte de la interfaz.
     */
    private static final float ALTO_REFERENCIA = 270;
    /** Hasta cuánto se aparta un golpe del ancla al nacer, en px de GUI, para que golpes seguidos no se encimen. */
    private static final float DISPERSION_X = 10;
    private static final float DISPERSION_Y = 4;

    private static final List<Icono> iconos = new ArrayList<>();
    private static final RandomSource random = RandomSource.create();

    // Cámara del último frame, para proyectar las anclas desde la capa del HUD
    private static final Matrix4f vista = new Matrix4f();
    private static final Matrix4f proyeccion = new Matrix4f();
    private static Vec3 camara;
    private static final Vector4f punto = new Vector4f();

    private static final class Icono {
        final int objetivo;
        final byte icono;
        final float fraccion;
        final Efectividad efectividad;
        final Vec3 ancla;
        /** Posición dentro de la fila de íconos del golpe más la dispersión, en px de GUI respecto del ancla. */
        final float dx;
        final float dy;
        int edad;
        int edadPulso = -100;

        Icono(int objetivo, byte icono, float fraccion, Efectividad efectividad, Vec3 ancla, float dx, float dy) {
            this.objetivo = objetivo;
            this.icono = icono;
            this.fraccion = fraccion;
            this.efectividad = efectividad;
            this.ancla = ancla;
            this.dx = dx;
            this.dy = dy;
        }
    }

    private HudDamageHecho() {
    }

    /** Llamado desde el paquete (hilo principal del cliente). Las entradas ya vienen ordenadas de mayor a menor daño. */
    public static void agregar(int objetivo, List<IconosDamagePacket.Entrada> entradas) {
        if (!ConfigCliente.mostrarHecho) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entidad = mc.level.getEntity(objetivo);
        if (entidad == null) return;

        Vec3 ancla = entidad.getBoundingBox().getCenter();
        float tamano = tamano();
        float separacion = tamano * 1.15f;
        float jitterX = (random.nextFloat() * 2 - 1) * DISPERSION_X;
        float jitterY = (random.nextFloat() * 2 - 1) * DISPERSION_Y;

        // Los elementos de un golpe salen juntos, en una fila centrada sobre el mob
        List<IconosDamagePacket.Entrada> nuevas = new ArrayList<>();
        for (IconosDamagePacket.Entrada entrada : entradas) {
            if (!latir(objetivo, entrada.icono())) nuevas.add(entrada);
        }
        for (int i = 0; i < nuevas.size(); i++) {
            IconosDamagePacket.Entrada entrada = nuevas.get(i);
            Efectividad efectividad = ConfigCliente.efectividadHecho ? entrada.efectividad() : Efectividad.NORMAL;
            float dx = (i - (nuevas.size() - 1) / 2f) * separacion + jitterX;
            iconos.add(new Icono(objetivo, entrada.icono(), entrada.fraccion(), efectividad, ancla, dx, jitterY));
        }
        while (iconos.size() > MAX_ICONOS) iconos.remove(0);
    }

    /** Si el mismo ícono acaba de salir sobre el mismo mob (barrido, golpes casi simultáneos), lo hace latir. */
    private static boolean latir(int objetivo, byte icono) {
        for (Icono existente : iconos) {
            if (existente.objetivo == objetivo && existente.icono == icono && existente.edad <= VENTANA_FUSION) {
                existente.edadPulso = existente.edad;
                return true;
            }
        }
        return false;
    }

    private static float tamano() {
        return 12 * ConfigCliente.escalaHecho;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // En AFTER_WEATHER la pose es la rotación de la cámara; en AFTER_LEVEL Forge pasa otra cosa
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        vista.set(event.getPoseStack().last().pose());
        proyeccion.set(event.getProjectionMatrix());
        camara = event.getCamera().getPosition();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            iconos.clear();
            return;
        }
        if (mc.isPaused()) return;

        iconos.forEach(icono -> icono.edad++);
        iconos.removeIf(icono -> icono.edad >= vida(icono));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        iconos.clear();
    }

    private static int vida(Icono icono) {
        return icono.efectividad == Efectividad.INMUNE ? Math.round(VIDA * 0.7f) : VIDA;
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int ancho, int alto) {
        if (iconos.isEmpty() || camara == null || !ConfigCliente.mostrarHecho) return;
        float tamano = tamano();
        float pantalla = alto / ALTO_REFERENCIA;

        for (Icono icono : iconos) {
            punto.set((float) (icono.ancla.x - camara.x), (float) (icono.ancla.y - camara.y),
                    (float) (icono.ancla.z - camara.z), 1f);
            vista.transform(punto);
            proyeccion.transform(punto);
            if (punto.w <= 0.05f) continue; // detrás de la cámara

            float sx = (punto.x / punto.w + 1f) / 2f * ancho;
            float sy = (1f - punto.y / punto.w) / 2f * alto;

            float edadExacta = icono.edad + partialTick;
            float t = Mth.clamp(edadExacta / vida(icono), 0f, 1f);

            // Perspectiva: el tamaño, la fila, el corrimiento y la subida se achican con la distancia
            float distancia = (float) camara.distanceTo(icono.ancla);
            float perspectiva = Mth.clamp(DISTANCIA_REFERENCIA / Math.max(distancia, 0.01f), ESCALA_MIN, ESCALA_MAX)
                    * pantalla;
            float tamanoIcono = tamano * perspectiva;

            float x = sx + icono.dx * perspectiva;
            float y = sy + (icono.dy - SUBIDA * t) * perspectiva;
            if (x < -tamanoIcono || x > ancho + tamanoIcono || y < -tamanoIcono || y > alto + tamanoIcono) continue;

            // Se desvanece desde que nace, de forma lineal
            float alpha = 1f - t;

            float escala = 1f;
            float edadDesdePulso = edadExacta - icono.edadPulso;
            if (edadDesdePulso < DURACION_PULSO) escala = 1f + 0.25f * (1f - edadDesdePulso / DURACION_PULSO);

            IconoFlotante.dibujar(g, icono.icono, icono.efectividad, icono.fraccion, x, y,
                    tamanoIcono * escala * IconoFlotante.escalaEfectividad(icono.efectividad), alpha);
        }
    }

    @Mod.EventBusSubscriber(modid = Ews.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    // Nombre distinto del Registro de HudDamageElemental: el EventBus de Forge nombra la clase que genera para
    // cada listener con el nombre simple de la clase, y dos "Registro" en el mismo paquete chocan
    public static final class RegistroHecho {
        private RegistroHecho() {
        }

        @SubscribeEvent
        public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
            // Debajo de todo el HUD vanilla: es parte del mundo, no tapa la hotbar, el chat ni los menús
            event.registerBelowAll("damage_hecho", HudDamageHecho::render);
        }
    }
}
