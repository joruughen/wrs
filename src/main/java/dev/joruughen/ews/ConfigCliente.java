package dev.joruughen.ews;

import dev.joruughen.ews.atributos.Elemento;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.Map;

/** Config del cliente ({@code ews-client.toml}): opciones puramente visuales. */
@Mod.EventBusSubscriber(modid = Ews.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ConfigCliente {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final String NEUTRAL_POR_DEFECTO = "minecraft:resistance";

    private static final Map<Elemento, ForgeConfigSpec.ConfigValue<String>> ICONOS = new EnumMap<>(Elemento.class);
    private static final ForgeConfigSpec.ConfigValue<String> ICONO_NEUTRAL;

    private static final ForgeConfigSpec.BooleanValue JADE_REGLAS;

    private static final Hud HUD_RECIBIDO;
    private static final Hud HUD_HECHO;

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
        BUILDER.comment("Efecto cuya textura se usa como ícono de cada elemento (en Jade y en el HUD de daño).",
                        "Escribí el id del efecto (por ejemplo \"minecraft:speed\" o, de otro mod, \"modid:efecto\").",
                        "Si el efecto no existe se usa el ícono por defecto.")
                .push("iconos");
        for (Elemento elemento : Elemento.values()) {
            ICONOS.put(elemento, BUILDER
                    .comment("default: " + elemento.efectoPorDefecto())
                    .define(elemento.id(), elemento.efectoPorDefecto(), ConfigCliente::esId));
        }
        ICONO_NEUTRAL = BUILDER
                .comment("Ícono del daño neutral (sin elemento: caída, cactus, la parte de un golpe que no tiene elemento...)",
                        "default: " + NEUTRAL_POR_DEFECTO)
                .define("neutral", NEUTRAL_POR_DEFECTO, ConfigCliente::esId);
        BUILDER.pop();

        BUILDER.comment("Información de los mobs en Jade.").push("jade");
        JADE_REGLAS = BUILDER
                .comment("Además de la configuración general del mob (daños, resistencias y debilidades), muestra sus reglas",
                        "por damage type (\"damage_types\" del datapack, por ejemplo \"Con daño magic:\") y su weapon_mode",
                        "default: false")
                .define("mostrar_reglas_damage_type", false);
        BUILDER.pop();

        BUILDER.comment("Íconos flotantes de los elementos de cada golpe.").push("hud");
        HUD_RECIBIDO = Hud.definir("recibido",
                "Daño que recibís: los íconos suben a la derecha de la hotbar y se desvanecen.",
                "(se suma al tamaño de GUI elegido, como la hotbar)");
        HUD_HECHO = Hud.definir("hecho",
                "Daño que hacés: los íconos salen desde el centro del mob golpeado, por delante de todo (se ven a través de bloques).",
                "(no depende del tamaño de GUI: ocupan siempre la misma parte de la pantalla)");
        BUILDER.pop();
    }

    static final ForgeConfigSpec SPEC = BUILDER.build();

    // Se reemplazan al recargar: el archivo se recarga en otro hilo mientras el cliente los lee al renderizar
    private static volatile Map<Elemento, ResourceLocation> iconos = new EnumMap<>(Elemento.class);
    private static volatile ResourceLocation iconoNeutral;

    public static volatile boolean jadeReglas = false;

    public static volatile boolean mostrarRecibido = true;
    public static volatile float escalaRecibido = 1.0f;
    public static volatile boolean efectividadRecibido = true;

    public static volatile boolean mostrarHecho = true;
    public static volatile float escalaHecho = 1.0f;
    public static volatile boolean efectividadHecho = true;

    private static boolean esId(Object valor) {
        return valor instanceof String s && ResourceLocation.tryParse(s) != null;
    }

    /** Id del efecto configurado para el ícono del elemento, o null si la config aún no cargó. */
    public static ResourceLocation iconoDe(Elemento elemento) {
        return iconos.get(elemento);
    }

    /** Efecto cuyo ícono representa al daño neutral: el de la config o, si no existe, el por defecto. */
    public static MobEffect efectoNeutral() {
        ResourceLocation configurado = iconoNeutral;
        MobEffect efecto = configurado != null ? ForgeRegistries.MOB_EFFECTS.getValue(configurado) : null;
        return efecto != null ? efecto : ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(NEUTRAL_POR_DEFECTO));
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        Map<Elemento, ResourceLocation> nuevos = new EnumMap<>(Elemento.class);
        for (Map.Entry<Elemento, ForgeConfigSpec.ConfigValue<String>> entrada : ICONOS.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entrada.getValue().get());
            if (id != null) nuevos.put(entrada.getKey(), id);
        }
        iconos = nuevos;
        iconoNeutral = ResourceLocation.tryParse(ICONO_NEUTRAL.get());

        jadeReglas = JADE_REGLAS.get();

        mostrarRecibido = HUD_RECIBIDO.mostrar().get();
        escalaRecibido = HUD_RECIBIDO.escala().get().floatValue();
        efectividadRecibido = HUD_RECIBIDO.mostrarEfectividad().get();

        mostrarHecho = HUD_HECHO.mostrar().get();
        escalaHecho = HUD_HECHO.escala().get().floatValue();
        efectividadHecho = HUD_HECHO.mostrarEfectividad().get();
    }
}
