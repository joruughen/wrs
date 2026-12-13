package dev.joruughen.ews;

import dev.joruughen.ews.atributos.Elemento;
import dev.joruughen.ews.cliente.SincronizarDebug;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * Config del cliente ({@code ews-client.toml}): cada jugador elige las suyas. Son todas visuales, salvo las de
 * debug, que el cliente le avisa al servidor (es el que calcula el daño y manda los mensajes).
 */
@Mod.EventBusSubscriber(modid = Ews.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ConfigCliente {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final String NEUTRAL_POR_DEFECTO = "effect:minecraft:resistance";

    /** Ícono configurado: la textura de un efecto o un ítem, con el id de uno u otro. */
    public record Icono(boolean item, ResourceLocation id) {

        private static final String PREFIJO_ITEM = "item:";
        private static final String PREFIJO_EFECTO = "effect:";

        /**
         * {@code "item:minecraft:blaze_rod"} es un ítem y {@code "effect:minecraft:speed"} un efecto; sin prefijo
         * se toma como efecto. El prefijo distingue un ítem y un efecto que se llamen igual. Null si no es válido.
         */
        @Nullable
        public static Icono leer(String texto) {
            String valor = texto.trim();
            boolean item = false;
            if (valor.startsWith(PREFIJO_ITEM)) {
                item = true;
                valor = valor.substring(PREFIJO_ITEM.length());
            } else if (valor.startsWith(PREFIJO_EFECTO)) {
                valor = valor.substring(PREFIJO_EFECTO.length());
            }
            ResourceLocation id = ResourceLocation.tryParse(valor);
            return id != null ? new Icono(item, id) : null;
        }
    }

    private static final Map<Elemento, ForgeConfigSpec.ConfigValue<String>> ICONOS = new EnumMap<>(Elemento.class);
    private static final ForgeConfigSpec.ConfigValue<String> ICONO_NEUTRAL;

    private static final ForgeConfigSpec.BooleanValue JADE_DETALLES;
    private static final ForgeConfigSpec.BooleanValue JADE_REGLAS;
    private static final ForgeConfigSpec.BooleanValue TOOLTIP_REGLAS;

    private static final Hud HUD_RECIBIDO;
    private static final Hud HUD_HECHO;

    private static final ForgeConfigSpec.BooleanValue DEBUG_DAMAGE;
    private static final ForgeConfigSpec.BooleanValue DEBUG_INFO;

    /** Opciones de uno de los dos HUD de daño; cada uno tiene su propia sección. */
    private record Hud(ForgeConfigSpec.BooleanValue mostrar, ForgeConfigSpec.DoubleValue escala,
                       ForgeConfigSpec.BooleanValue mostrarEfectividad) {

        static Hud definir(String seccion, String descripcion, String tamano) {
            BUILDER.comment(descripcion).push(seccion);
            Hud hud = new Hud(
                    BUILDER.comment("Muestra los íconos", "default: true")
                            .define("mostrar", true),
                    BUILDER.comment("Tamaño de los íconos " + tamano, "default: 1.0")
                            .defineInRange("escala", 1.0, 0.5, 2.0),
                    BUILDER.comment("Marca si el golpe dio en una debilidad (más grande), una resistencia (más chico y apagado)",
                                    "o una inmunidad (gris y breve)", "default: true")
                            .define("mostrar_efectividad", true));
            BUILDER.pop();
            return hud;
        }
    }

    static {
        BUILDER.comment("Ícono de cada elemento (en Jade y en el HUD de daño): la textura de un efecto o un ítem.",
                        "Escribí \"effect:\" o \"item:\" y el id, por ejemplo \"effect:minecraft:speed\" o \"item:minecraft:blaze_rod\"",
                        "(de otro mod: \"item:modid:item\"). Sin prefijo se toma como efecto.",
                        "Si el efecto o el ítem no existe se usa el ícono por defecto.")
                .push("iconos");
        for (Elemento elemento : Elemento.values()) {
            String porDefecto = "effect:" + elemento.efectoPorDefecto();
            ICONOS.put(elemento, BUILDER
                    .comment("default: " + porDefecto)
                    .define(elemento.id(), porDefecto, ConfigCliente::esIcono));
        }
        ICONO_NEUTRAL = BUILDER
                .comment("Ícono del daño neutral (sin elemento: caída, cactus, la parte de un golpe que no tiene elemento...)",
                        "default: " + NEUTRAL_POR_DEFECTO)
                .define("neutral", NEUTRAL_POR_DEFECTO, ConfigCliente::esIcono);
        BUILDER.pop();

        BUILDER.comment("Información de los mobs en Jade.").push("jade");
        JADE_DETALLES = BUILDER
                .comment("Muestra el nombre del atributo junto al número (no solo el ícono)", "default: false")
                .define("detalles", false);
        JADE_REGLAS = BUILDER
                .comment("Además de la configuración general del mob (daños, resistencias y debilidades), muestra sus reglas",
                        "por damage type (\"damage_types\" del datapack, por ejemplo \"Con daño magic:\") y su weapon_mode",
                        "default: false")
                .define("mostrar_reglas_damage_type", false);
        BUILDER.pop();

        BUILDER.comment("Tooltip de los ítems.").push("tooltips");
        TOOLTIP_REGLAS = BUILDER
                .comment("Muestra las reglas por damage type (\"damage_types\" del datapack) del ítem", "default: true")
                .define("mostrar_reglas_damage_type", true);
        BUILDER.pop();

        BUILDER.comment("Íconos flotantes de los elementos de cada golpe.").push("hud");
        HUD_RECIBIDO = Hud.definir("recibido",
                "Daño que recibís: los íconos suben a la derecha de la hotbar y se desvanecen.",
                "(se suma al tamaño de GUI elegido, como la hotbar)");
        HUD_HECHO = Hud.definir("hecho",
                "Daño que hacés: los íconos salen desde el centro del mob golpeado, por delante de todo (se ven a través de bloques).",
                "(no depende del tamaño de GUI: ocupan siempre la misma parte de la pantalla)");
        BUILDER.pop();

        BUILDER.comment("Mensajes en el chat sobre los golpes que das y recibís (los calcula el servidor; solo los ves vos).")
                .push("debug");
        DEBUG_DAMAGE = BUILDER
                .comment("El cálculo de cada golpe: daño inicial, daño de cada elemento (solo los distintos de 0) y daño final",
                        "default: false")
                .define("debug_damage", false);
        DEBUG_INFO = BUILDER
                .comment("Los datos de cada golpe: damage type, atacante/objetivo y qué perfil o regla del datapack se usó",
                        "default: false")
                .define("debug_info", false);
        BUILDER.pop();
    }

    static final ForgeConfigSpec SPEC = BUILDER.build();

    // Se reemplazan al recargar: el archivo se recarga en otro hilo mientras el cliente los lee al renderizar
    private static volatile Map<Elemento, Icono> iconos = new EnumMap<>(Elemento.class);
    private static volatile Icono iconoNeutral;
    /** Cambia cada vez que se recarga la config, para que el cliente rehaga lo que calculó con los íconos. */
    private static volatile int generacionIconos;

    public static volatile boolean jadeDetalles = false;
    public static volatile boolean jadeReglas = false;
    public static volatile boolean tooltipReglas = true;

    public static volatile boolean mostrarRecibido = true;
    public static volatile float escalaRecibido = 1.0f;
    public static volatile boolean efectividadRecibido = true;

    public static volatile boolean mostrarHecho = true;
    public static volatile float escalaHecho = 1.0f;
    public static volatile boolean efectividadHecho = true;

    public static volatile boolean debugDamage = false;
    public static volatile boolean debugInfo = false;

    private static boolean esIcono(Object valor) {
        return valor instanceof String s && Icono.leer(s) != null;
    }

    /** Ícono configurado para el elemento, o null si la config aún no cargó. */
    @Nullable
    public static Icono iconoDe(Elemento elemento) {
        return iconos.get(elemento);
    }

    /** Ícono configurado para el daño neutral, o null si la config aún no cargó. */
    @Nullable
    public static Icono iconoNeutral() {
        return iconoNeutral;
    }

    public static int generacionIconos() {
        return generacionIconos;
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        Map<Elemento, Icono> nuevos = new EnumMap<>(Elemento.class);
        for (Map.Entry<Elemento, ForgeConfigSpec.ConfigValue<String>> entrada : ICONOS.entrySet()) {
            Icono icono = Icono.leer(entrada.getValue().get());
            if (icono != null) nuevos.put(entrada.getKey(), icono);
        }
        iconos = nuevos;
        iconoNeutral = Icono.leer(ICONO_NEUTRAL.get());
        generacionIconos++;

        jadeDetalles = JADE_DETALLES.get();
        jadeReglas = JADE_REGLAS.get();
        tooltipReglas = TOOLTIP_REGLAS.get();

        mostrarRecibido = HUD_RECIBIDO.mostrar().get();
        escalaRecibido = HUD_RECIBIDO.escala().get().floatValue();
        efectividadRecibido = HUD_RECIBIDO.mostrarEfectividad().get();

        mostrarHecho = HUD_HECHO.mostrar().get();
        escalaHecho = HUD_HECHO.escala().get().floatValue();
        efectividadHecho = HUD_HECHO.mostrarEfectividad().get();

        debugDamage = DEBUG_DAMAGE.get();
        debugInfo = DEBUG_INFO.get();
        // Si ya estás en un mundo, el servidor se entera del cambio de debug sin tener que volver a entrar
        if (event instanceof ModConfigEvent.Reloading) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> SincronizarDebug::alRecargarConfig);
        }
    }
}
