package dev.joruughen.ews.eventos;

import dev.joruughen.ews.Config;
import dev.joruughen.ews.Ews;
import dev.joruughen.ews.atributos.Elemento;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

@Mod.EventBusSubscriber(
        modid = Ews.MODID,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class MostrarCalculo {

    private static float damageOriginal;
    private static Map<Elemento, Double> desglose = new EnumMap<>(Elemento.class);
    private static double damageNeutro;
    private static double damageModificado;
    private static ResourceLocation damageType;
    private static LivingEntity origenAtacante;
    private static LivingEntity origenVictima;
    private static String perfilAtaque;
    private static String perfilResistencia;
    private static ItemStack armaGuardada;

    @SubscribeEvent
    public static void onLivingHurt(LivingDamageEvent event) {

        if (Config.debugDamage || Config.debugInfo) {
            if (event.getSource().getEntity() instanceof ServerPlayer atacante) {
                mostrar(atacante, false);
            }

            if (event.getEntity() instanceof ServerPlayer victima) {

                if (damageOriginal == 0) {
                    if (Config.debugInfo) {
                        String noDataType = new ResourceLocation(event.getSource().getMsgId().toLowerCase(Locale.ROOT)).toString();

                        victima.sendSystemMessage(Component.translatable(Ews.MODID + ".no_data", noDataType)
                                .withStyle(ChatFormatting.WHITE));
                    }
                } else {
                    mostrar(victima, true);
                }
            }
        }

        damageOriginal = 0;
        desglose = new EnumMap<>(Elemento.class);
        damageNeutro = 0;
        damageModificado = 0;
        damageType = null;
        origenAtacante = null;
        origenVictima = null;
        perfilAtaque = null;
        perfilResistencia = null;
        armaGuardada = null;

    }

    private static void mostrar(ServerPlayer jugador, boolean esVictima) {
        if (Config.debugDamage) {
            mensaje(jugador, Ews.MODID + ".initial_damage", damageOriginal, ChatFormatting.GREEN);
            for (Elemento elemento : Elemento.values()) {
                double valor = desglose.getOrDefault(elemento, 0.0);
                if (valor != 0) {
                    mensaje(jugador, Ews.MODID + ".value." + elemento.id(), valor, elemento.color());
                }
            }
            if (damageNeutro != 0) {
                mensaje(jugador, Ews.MODID + ".value.neutral", damageNeutro, ChatFormatting.GRAY);
            }
            mensaje(jugador, Ews.MODID + ".final_damage", damageModificado, ChatFormatting.GREEN);
        }

        if (!Config.debugInfo) return;

        jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.damage_type",
                        damageType != null ? damageType.toString() : "?")
                .withStyle(ChatFormatting.AQUA));

        if (perfilAtaque != null) {
            jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.attack_profile", perfilAtaque)
                    .withStyle(ChatFormatting.AQUA));
        }
        if (armaGuardada != null) {
            jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.saved_weapon",
                            ForgeRegistries.ITEMS.getKey(armaGuardada.getItem()).toString())
                    .withStyle(ChatFormatting.AQUA));
        }
        if (perfilResistencia != null) {
            jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.resist_profile", perfilResistencia)
                    .withStyle(ChatFormatting.AQUA));
        }

        if (esVictima) {
            if (origenAtacante != null) {
                jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.attacker", origenAtacante.getName())
                        .withStyle(ChatFormatting.AQUA));
            }
        } else if (origenVictima != null) {
            jugador.sendSystemMessage(Component.translatable(Ews.MODID + ".debug.target", origenVictima.getName())
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    public static void obtenerDatos(float damageOriginal, Map<Elemento, Double> desglose, double damageNeutro, double damageModificado,
                                     ResourceLocation damageType, LivingEntity atacante, LivingEntity victima,
                                     String perfilAtaque, String perfilResistencia, ItemStack armaGuardada) {
        MostrarCalculo.perfilAtaque = perfilAtaque;
        MostrarCalculo.armaGuardada = armaGuardada;
        MostrarCalculo.perfilResistencia = perfilResistencia;
        MostrarCalculo.damageOriginal = damageOriginal;
        MostrarCalculo.desglose = desglose;
        MostrarCalculo.damageNeutro = damageNeutro;
        MostrarCalculo.damageModificado = damageModificado;
        MostrarCalculo.damageType = damageType;
        MostrarCalculo.origenAtacante = atacante;
        MostrarCalculo.origenVictima = victima;
    }

    private static void mensaje(ServerPlayer serverPlayer, String translatable, double damage, ChatFormatting color) {
        serverPlayer.sendSystemMessage(Component.translatable(translatable, damage)
                .withStyle(color));
    }

}
