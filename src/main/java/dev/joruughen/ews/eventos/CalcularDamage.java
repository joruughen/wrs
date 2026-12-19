package dev.joruughen.ews.eventos;

import dev.joruughen.ews.Ews;
import dev.joruughen.ews.atributos.Elemento;
import dev.joruughen.ews.atributos.PerfilElemental;
import dev.joruughen.ews.data.DamageTypeData;
import dev.joruughen.ews.data.DataLoaderEvent;
import dev.joruughen.ews.network.IconosDamagePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(
        modid = Ews.MODID,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class CalcularDamage {

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victima = event.getEntity();
        if (victima == null) return;

        DamageSource source = event.getSource();

        // La fuente de daño no siempre es una entidad viviente (ej. TNT, cactus): evitamos el ClassCastException.
        LivingEntity atacante = source.getEntity() instanceof LivingEntity fuente ? fuente : null;
        if (atacante != null && source.isIndirect() && source.getDirectEntity() instanceof LivingEntity atacanteDirecto) {
            atacante = atacanteDirecto;
        }

        // Si un jugador lanzó un proyectil, el arma con la que lo lanzó cuenta como la de su mano principal
        GuardarArmaProyectil.ArmaGuardada armaGuardada = GuardarArmaProyectil.armaGuardada(source, atacante);

        float damageOriginal = event.getAmount();

        ResourceKey<DamageType> damageTypeResourceKey = source.typeHolder().unwrapKey().orElse(null);
        ResourceLocation damagetype = damageTypeResourceKey != null ? damageTypeResourceKey.location() : null;

        DamageTypeData dataDamage = damagetype != null ? DataLoaderEvent.DAMAGE_TYPES.getData().get(damagetype) : null;
        boolean especial = dataDamage != null && dataDamage.special();

        // Perfil de ataque: regla del atacante (o de un ítem que lleva equipado) para este damage type > damage_types "special"
        // > perfil por defecto del atacante > damage_types normal (solo sin atacante)
        PerfilElemental.Resultado ataque;
        if (atacante != null && (!especial || PerfilElemental.tieneReglaAtaque(atacante, source, armaGuardada))) {
            ataque = PerfilElemental.ataque(atacante, source, armaGuardada);
        } else if (dataDamage != null) {
            ataque = PerfilElemental.desdeDamageType(dataDamage, damagetype, source);
        } else {
            // Sin perfil (caída, cactus, mobs sin datos...): todo el golpe es neutral
            IconosDamagePacket.enviar(victima, source.getEntity(), List.of(
                    new IconosDamagePacket.Entrada(IconosDamagePacket.NEUTRAL, 1f, IconosDamagePacket.Efectividad.NORMAL, 0f)));
            return;
        }

        // Las resistencias de la víctima (con sus reglas por damage type) se aplican en todos los casos
        PerfilElemental.Resultado resistencia = PerfilElemental.resistencia(victima, source);

        Map<Elemento, Double> desglose = new EnumMap<>(Elemento.class);
        for (Elemento elemento : Elemento.values()) {
            desglose.put(elemento, calcularDamage(ataque.valor(elemento), resistencia.valor(elemento), damageOriginal));
        }

        double damageModificado = desglose.values().stream().mapToDouble(Double::doubleValue).sum();

        // Daño neutro ("neutral" en un archivo de damage_types): pasa tal cual, sin resistencias
        double damageNeutro = damageOriginal * (ataque.neutral() / 100);
        damageModificado += damageNeutro;

        // Si el perfil de ataque no llega a 100, el resto del golpe entra como daño sin tipo (sin resistencias)
        double atributosMinimos = 100 - ataque.total();
        double damageSinTipo = atributosMinimos > 0 ? damageOriginal * (atributosMinimos / 100) : 0;
        damageModificado += damageSinTipo;

        event.setAmount((float) damageModificado);

        IconosDamagePacket.enviar(victima, source.getEntity(),
                entradasIconos(ataque, resistencia, desglose, damageNeutro + damageSinTipo, damageOriginal));

        MostrarCalculo.obtenerDatos(damageOriginal, desglose, damageNeutro, damageModificado, damagetype, atacante, victima,
                ataque.descripcion(), resistencia.descripcion(), armaGuardada != null ? armaGuardada.arma() : null);
    }

    // Un elemento aparece si tiene % de ataque en el golpe (aunque la víctima lo anule: se muestra como inmune).
    // El neutral solo aparece si no hay ningún elemento. Ordenadas de mayor a menor daño.
    private static List<IconosDamagePacket.Entrada> entradasIconos(PerfilElemental.Resultado ataque, PerfilElemental.Resultado resistencia,
                                                                   Map<Elemento, Double> desglose, double damageNeutral, float damageOriginal) {
        List<IconosDamagePacket.Entrada> entradas = new ArrayList<>();
        float base = damageOriginal > 0 ? damageOriginal : 1;

        for (Elemento elemento : Elemento.values()) {
            if (ataque.valor(elemento) <= 0) continue;
            entradas.add(new IconosDamagePacket.Entrada((byte) elemento.ordinal(),
                    (float) (desglose.get(elemento) / base),
                    IconosDamagePacket.Efectividad.de(resistencia.valor(elemento)),
                    (float) resistencia.valor(elemento)));
        }
        // El neutral solo representa golpes sin ningún elemento: si hay alguno, el resto sin tipo no lleva ícono
        if (entradas.isEmpty() && damageNeutral > 0) {
            entradas.add(new IconosDamagePacket.Entrada(IconosDamagePacket.NEUTRAL, (float) (damageNeutral / base),
                    IconosDamagePacket.Efectividad.NORMAL, 0f));
        }

        entradas.sort(Comparator.comparingDouble(IconosDamagePacket.Entrada::fraccion).reversed());
        return entradas;
    }

    public static double calcularDamage(double ataqueValor, double defensaValor, float damageOriginal) {

        double damageFinal = 0.0;

        if (ataqueValor > 0) {
            damageFinal = damageOriginal * (ataqueValor / 100);
            damageFinal = calcularResistencia(damageFinal, defensaValor);
        }

        return damageFinal;
    }

    public static double calcularResistencia(double damage, double resistencia) {
        if (resistencia > 0 && resistencia <= 100) {
            damage *= 1 - (resistencia / 100);
        } else if (resistencia > 0) {
            damage = 0;
        } else damage *= 1 + (Math.abs(resistencia) / 100);

        return damage;
    }

}
