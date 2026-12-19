package dev.joruughen.ews.atributos;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import dev.joruughen.ews.data.AtributosDataType;
import dev.joruughen.ews.data.DamageTypeData;
import dev.joruughen.ews.data.DataLoaderEvent;
import dev.joruughen.ews.data.Modificador;
import dev.joruughen.ews.data.ModoArma;
import dev.joruughen.ews.data.ReglaDamageType;
import dev.joruughen.ews.eventos.AgregarModificadorItem;
import dev.joruughen.ews.eventos.AgregarModificadorItem.ModificadorAplicado;
import dev.joruughen.ews.eventos.GuardarArmaProyectil.ArmaGuardada;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Calcula los valores elementales (ataque o resistencia) que una entidad tiene contra un damage type
 * concreto, aplicando las reglas "damage_types" de su archivo de entities/groups y de los ítems que
 * tiene equipados. Si nada define reglas para ese damage type, el resultado es exactamente el valor
 * actual de sus atributos (comportamiento de siempre).
 *
 * <p>En ataque se puede pasar un "arma guardada": el arma con la que un jugador lanzó el proyectil que hizo
 * el daño. Ocupa el lugar de la mano principal, porque al impactar el jugador puede tener otra cosa en la mano
 * (o nada, si lanzó un tridente). Si se lanzó con la mano secundaria, esa mano cuenta como vacía.
 */
public final class PerfilElemental {

    /**
     * Valores por elemento, porcentaje de daño neutro (sin elemento, sin resistencias; solo lo dan los archivos de
     * damage_types con "neutral") y descripción de las reglas que se usaron (para el modo debug).
     */
    public record Resultado(Map<Elemento, Double> valores, double neutral, List<String> reglas) {
        public double valor(Elemento elemento) {
            return valores.getOrDefault(elemento, 0.0);
        }

        /** Total del perfil: elementos + neutral. Lo que falte para 100 también es daño sin elemento. */
        public double total() {
            return valores.values().stream().mapToDouble(Double::doubleValue).sum() + neutral;
        }

        public String descripcion() {
            return reglas.isEmpty() ? "default" : String.join(" | ", reglas);
        }
    }

    /** Tope del perfil de ataque (y de lo que aporta una regla) salvo en player_attack. */
    private static final double TOPE_ATAQUE = 100.0;

    /**
     * Orden en que se busca el ítem cuya regla de ataque se usa cuando no se sabe de cuál salió el golpe:
     * mano principal, mano secundaria y armadura de arriba a abajo.
     */
    private static final EquipmentSlot[] JERARQUIA_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private PerfilElemental() {
    }

    /** Golpe cuerpo a cuerpo de un jugador: el único ataque cuyo perfil puede pasar de 100. */
    public static boolean esAtaqueJugador(DamageSource source) {
        return source.is(DamageTypes.PLAYER_ATTACK);
    }

    /** @param armaGuardada arma con la que se lanzó el proyectil del daño (ver {@code GuardarArmaProyectil}), o null */
    public static Resultado ataque(LivingEntity atacante, DamageSource source, @Nullable ArmaGuardada armaGuardada) {
        return calcular(atacante, source, false, armaGuardada);
    }

    public static Resultado resistencia(LivingEntity victima, DamageSource source) {
        return calcular(victima, source, true, null);
    }

    /**
     * ¿La configuración del atacante tiene una regla de ataque (con elementos) para este damage type, ya sea
     * en la propia entidad o en un ítem que lleva equipado? Si la tiene, esa regla manda incluso sobre un
     * archivo de damage_types con "special". Con arma guardada, esa arma cuenta como la de la mano principal; con
     * weapon_mode "mob", el arma de la mano principal no cuenta.
     */
    public static boolean tieneReglaAtaque(LivingEntity entidad, DamageSource source, @Nullable ArmaGuardada armaGuardada) {
        Holder<DamageType> tipo = source.typeHolder();

        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entidad.getType());
        AtributosDataType datos = DataLoaderEvent.datosEntidad(entityId);
        ReglaDamageType reglaEntidad = datos != null ? ReglaDamageType.buscar(datos.damageTypes(), tipo, false) : null;
        if (reglaEntidad != null && reglaEntidad.tieneModificadores(false)) return true;

        // Con keep_bonuses: false la regla de la entidad (aunque no tenga elementos) deja fuera a los ítems
        if (reglaEntidad != null && !reglaEntidad.keepBonuses()) return false;

        boolean ignorarArma = modoArma(datos, reglaEntidad, false) == ModoArma.MOB;

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = itemEn(entidad, slot, armaGuardada, ignorarArma);
            if (stack.isEmpty()) continue;

            AtributosDataType datosItem = DataLoaderEvent.datosItem(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            if (datosItem == null || datosItem.damageTypes().isEmpty()) continue;

            ReglaDamageType regla = ReglaDamageType.buscar(datosItem.damageTypes(), tipo, false);
            if (regla == null) continue;

            for (Modificador modificador : regla.modifiers()) {
                if (esDeCategoria(modificador.atributo(), false) && modificador.aplicaEnSlot(slot)) return true;
            }
        }
        return false;
    }

    /**
     * Perfil de ataque fijo de un archivo de la carpeta damage_types. Salvo en player_attack, si elementos +
     * neutral pasan de 100 se escalan proporcionalmente a 100.
     */
    public static Resultado desdeDamageType(DamageTypeData data, ResourceLocation damageType, DamageSource source) {
        Map<Elemento, Double> valores = new EnumMap<>(Elemento.class);
        for (Elemento elemento : Elemento.values()) {
            valores.put(elemento, elemento.valorEn(data.damage()));
        }
        double neutral = Math.max(0.0, data.damage().getNeutral());
        String descripcion = "damage_types/" + damageType + (neutral > 0 ? " [neutral]" : "");

        double total = valores.values().stream().mapToDouble(valor -> Math.max(0.0, valor)).sum() + neutral;
        if (!esAtaqueJugador(source) && total > TOPE_ATAQUE) {
            double factor = TOPE_ATAQUE / total;
            valores.replaceAll((elemento, valor) -> valor > 0 ? valor * factor : valor);
            neutral *= factor;
            descripcion += String.format(Locale.ROOT, " [tope 100, x%.2f]", factor);
        }
        return new Resultado(valores, neutral, List.of(descripcion));
    }

    /**
     * Slot del único ítem cuya regla de ataque se usa en este golpe (o null si ningún ítem tiene una regla de
     * ataque que aplique en su slot). Primero el ítem del que se sabe que salió el golpe: el arma guardada del
     * proyectil (va en la mano principal) o, si la entidad está usando un ítem (clic derecho mantenido), el de esa
     * mano. Si ese no tiene regla, o no se sabe de dónde salió, la jerarquía {@link #JERARQUIA_SLOTS}.
     */
    @Nullable
    private static EquipmentSlot slotReglaAtaque(LivingEntity entidad, Holder<DamageType> tipo, @Nullable ArmaGuardada armaGuardada, boolean ignorarArma) {
        List<EquipmentSlot> orden = new ArrayList<>(JERARQUIA_SLOTS.length + 1);
        if (armaGuardada != null) {
            orden.add(EquipmentSlot.MAINHAND);
        } else if (entidad.isUsingItem()) {
            orden.add(entidad.getUsedItemHand() == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
        }
        orden.addAll(List.of(JERARQUIA_SLOTS));

        for (EquipmentSlot slot : orden) {
            ItemStack stack = itemEn(entidad, slot, armaGuardada, ignorarArma);
            if (stack.isEmpty()) continue;

            AtributosDataType datosItem = DataLoaderEvent.datosItem(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            if (datosItem == null || datosItem.damageTypes().isEmpty()) continue;

            ReglaDamageType regla = ReglaDamageType.buscar(datosItem.damageTypes(), tipo, false);
            if (regla == null) continue;

            for (Modificador modificador : regla.modifiers()) {
                if (esDeCategoria(modificador.atributo(), false) && modificador.aplicaEnSlot(slot)) return slot;
            }
        }
        return null;
    }

    /**
     * Ítem de ese slot para el cálculo. Con weapon_mode "mob", la mano principal cuenta como vacía. Con arma
     * guardada: en la mano principal va el arma guardada, y si se lanzó con la mano secundaria, esa mano cuenta
     * como vacía.
     */
    private static ItemStack itemEn(LivingEntity entidad, EquipmentSlot slot, @Nullable ArmaGuardada armaGuardada, boolean ignorarArma) {
        if (ignorarArma && slot == EquipmentSlot.MAINHAND) return ItemStack.EMPTY;
        if (armaGuardada != null) {
            if (slot == EquipmentSlot.MAINHAND) return armaGuardada.arma();
            if (slot == EquipmentSlot.OFFHAND && armaGuardada.mano() == InteractionHand.OFF_HAND) return ItemStack.EMPTY;
        }
        return entidad.getItemBySlot(slot);
    }

    private static Resultado calcular(LivingEntity entidad, DamageSource source, boolean resist, @Nullable ArmaGuardada armaGuardada) {
        Holder<DamageType> tipo = source.typeHolder();
        List<String> descripcion = new ArrayList<>();

        // 1) Regla de la propia entidad (entities / groups)
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entidad.getType());
        AtributosDataType datosEntidad = DataLoaderEvent.datosEntidad(entityId);
        ReglaDamageType reglaEntidad = datosEntidad != null ? ReglaDamageType.buscar(datosEntidad.damageTypes(), tipo, resist) : null;
        boolean conservarBonos = reglaEntidad == null || reglaEntidad.keepBonuses();
        // Una regla con solo weapon_mode (sin modificadores) no toca el perfil base
        ReglaDamageType reglaBase = reglaEntidad != null && reglaEntidad.tieneModificadores(resist) ? reglaEntidad : null;
        ModoArma modoArma = modoArma(datosEntidad, reglaEntidad, resist);
        // weapon_mode "mob": el arma de la mano principal no aporta nada (ni atributos ni reglas)
        boolean ignorarArma = modoArma == ModoArma.MOB;

        if (reglaEntidad != null) {
            descripcion.add(entityId + " [" + describir(reglaEntidad) + "]");
        }

        // 2) Reglas de los ítems equipados: cambian solo lo que aporta ese ítem. En resistencia se usan las de
        // todos los ítems; en ataque, la de un solo ítem (ver slotReglaAtaque), y los demás ítems con regla para
        // este damage type no aportan ataque en este golpe.
        Set<UUID> quitar = new HashSet<>();
        List<ModificadorAplicado> agregar = new ArrayList<>();
        List<ModificadorAplicado> agregarMano = new ArrayList<>();
        EquipmentSlot slotRegla = !resist && conservarBonos ? slotReglaAtaque(entidad, tipo, armaGuardada, ignorarArma) : null;

        if (conservarBonos) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack stack = itemEn(entidad, slot, armaGuardada, ignorarArma);
                if (stack.isEmpty()) continue;

                ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
                AtributosDataType datosItem = DataLoaderEvent.datosItem(itemId);
                if (datosItem == null || datosItem.damageTypes().isEmpty()) continue;

                ReglaDamageType regla = ReglaDamageType.buscar(datosItem.damageTypes(), tipo, resist);
                if (regla == null) continue;

                String lugar = slot == EquipmentSlot.MAINHAND && armaGuardada != null ? slot.getName() + ", guardada" : slot.getName();

                if (!resist && slotRegla != null && slot != slotRegla) {
                    // Otro ítem con regla para este damage type que no es el elegido: no aporta nada de ataque
                    // (ni del datapack ni de otros mods)
                    for (ModificadorAplicado base : AgregarModificadorItem.modificadoresBase(stack, slot, false)) {
                        if (esDeCategoria(base.idAtributo(), false)) quitar.add(base.modificador().getId());
                    }
                    stack.getAttributeModifiers(slot).forEach((atributo, modificador) -> {
                        ResourceLocation idAtributo = ForgeRegistries.ATTRIBUTES.getKey(atributo);
                        if (idAtributo != null && esDeCategoria(idAtributo, false)) quitar.add(modificador.getId());
                    });
                    descripcion.add(itemId + " (" + lugar + ") [ignorado: se usa la regla de " + slotRegla.getName() + "]");
                    continue;
                }

                for (ModificadorAplicado base : AgregarModificadorItem.modificadoresBase(stack, slot, false)) {
                    if (reemplaza(regla, base.idAtributo(), resist)) {
                        quitar.add(base.modificador().getId());
                    }
                }

                List<Modificador> modificadores = regla.modifiers();
                for (int i = 0; i < modificadores.size(); i++) {
                    Modificador modificador = modificadores.get(i);
                    if (!esDeCategoria(modificador.atributo(), resist) || !modificador.aplicaEnSlot(slot)) continue;

                    Attribute atributo = ForgeRegistries.ATTRIBUTES.getValue(modificador.atributo());
                    if (atributo == null) continue;

                    String nombre = "regla:" + itemId + ":" + slot + ":" + i;
                    ModificadorAplicado aplicado = new ModificadorAplicado(modificador.atributo(), atributo, new AttributeModifier(
                            UUID.nameUUIDFromBytes(nombre.getBytes()), nombre, modificador.valorParaModificador(), modificador.operacion()));
                    agregar.add(aplicado);
                    if (slot == EquipmentSlot.MAINHAND) agregarMano.add(aplicado);
                }

                descripcion.add(itemId + " (" + lugar + ") [" + describir(regla) + "]");
            }
        }

        // 3) weapon_mode: ¿el arma de la mano principal aporta algún elemento de ataque para este daño?
        boolean armaAporta = false;
        if ((modoArma == ModoArma.WEAPON || modoArma == ModoArma.SHARE) && conservarBonos) {
            for (ModificadorAplicado base : AgregarModificadorItem.modificadoresBase(itemEn(entidad, EquipmentSlot.MAINHAND, armaGuardada, ignorarArma), EquipmentSlot.MAINHAND, false)) {
                if (!quitar.contains(base.modificador().getId()) && aportaAtaque(base)) armaAporta = true;
            }
            for (ModificadorAplicado aplicado : agregarMano) {
                if (aportaAtaque(aplicado)) armaAporta = true;
            }
        }
        boolean ignorarBase = armaAporta && modoArma == ModoArma.WEAPON;

        // 4) Valor final por elemento. En ataque también se calcula "resto": el valor sin lo que aportan las reglas
        // (la de la entidad y la del ítem elegido), para darles prioridad al aplicar el tope de 100.
        Map<Elemento, Double> valores = new EnumMap<>(Elemento.class);
        Map<Elemento, Double> resto = new EnumMap<>(Elemento.class);
        boolean sinReglas = reglaBase == null && quitar.isEmpty() && agregar.isEmpty() && !ignorarBase
                && armaGuardada == null && !ignorarArma;

        // Lo que aporta el ítem que la entidad tiene ahora en la mano principal (todo lo que da ese ítem, del
        // datapack y de otros mods, como afijos) se quita con weapon_mode "mob", y con arma guardada se cambia por
        // lo que aporta el arma guardada. Si el arma guardada se lanzó con la mano secundaria, también se quita lo
        // que aporta el ítem de esa mano.
        Multimap<Attribute, AttributeModifier> manoActual = ArrayListMultimap.create();
        Multimap<Attribute, AttributeModifier> manoGuardada = ImmutableMultimap.of();
        if (armaGuardada != null || ignorarArma) {
            manoActual.putAll(entidad.getMainHandItem().getAttributeModifiers(EquipmentSlot.MAINHAND));
        }
        if (armaGuardada != null) {
            if (armaGuardada.mano() == InteractionHand.OFF_HAND) {
                manoActual.putAll(entidad.getOffhandItem().getAttributeModifiers(EquipmentSlot.OFFHAND));
            }
            if (!ignorarArma) manoGuardada = armaGuardada.arma().getAttributeModifiers(EquipmentSlot.MAINHAND);
        }

        for (Elemento elemento : Elemento.values()) {
            Attribute atributo = Atributos.de(elemento, resist);
            AttributeInstance instancia = entidad.getAttribute(atributo);

            if (instancia == null) {
                valores.put(elemento, 0.0);
                resto.put(elemento, 0.0);
                continue;
            }
            if (sinReglas) {
                valores.put(elemento, instancia.getValue());
                resto.put(elemento, instancia.getValue());
                continue;
            }

            ResourceLocation idAtributo = ForgeRegistries.ATTRIBUTES.getKey(atributo);
            double base = ignorarBase ? 0.0 : baseConRegla(instancia.getBaseValue(), reglaBase, idAtributo, resist);
            double baseSinRegla = ignorarBase ? 0.0 : baseSinRegla(instancia.getBaseValue(), reglaBase);

            List<AttributeModifier> modificadores = new ArrayList<>();
            List<AttributeModifier> modificadoresSinRegla = new ArrayList<>();
            if (conservarBonos) {
                Set<UUID> deManoActual = new HashSet<>();
                for (AttributeModifier modificador : manoActual.get(atributo)) deManoActual.add(modificador.getId());

                for (AttributeModifier modificador : instancia.getModifiers()) {
                    if (!quitar.contains(modificador.getId()) && !deManoActual.contains(modificador.getId())) modificadores.add(modificador);
                }
                for (AttributeModifier modificador : manoGuardada.get(atributo)) {
                    if (!quitar.contains(modificador.getId())) modificadores.add(modificador);
                }
                modificadoresSinRegla.addAll(modificadores);
                for (ModificadorAplicado aplicado : agregar) {
                    if (aplicado.atributo() == atributo) modificadores.add(aplicado.modificador());
                }
            }

            valores.put(elemento, calcularValor(atributo, base, modificadores));
            resto.put(elemento, calcularValor(atributo, baseSinRegla, modificadoresSinRegla));
        }

        // 4.5) Tope de 100 en ataque: lo que aportan las reglas nunca pasa de 100, y el perfil entero tampoco salvo
        // en player_attack. Las reglas tienen prioridad: el resto se escala para llenar solo lo que quede libre.
        // Una entidad con "limit_break": true no tiene tope.
        if (!resist) {
            if (datosEntidad != null && datosEntidad.rompeLimite()) {
                if (valores.values().stream().mapToDouble(Double::doubleValue).sum() > TOPE_ATAQUE) {
                    descripcion.add(entityId + " [limit_break]");
                }
            } else {
                limitarAtaque(valores, resto, esAtaqueJugador(source) ? Double.POSITIVE_INFINITY : TOPE_ATAQUE, descripcion);
            }
        }

        // 5) weapon_mode share: si mob + arma pasan de 100, se reparte el golpe proporcionalmente
        if (armaAporta && modoArma == ModoArma.SHARE) {
            double total = valores.values().stream().mapToDouble(Double::doubleValue).sum();
            if (total > 100.0) {
                double factor = 100.0 / total;
                valores.replaceAll((elemento, valor) -> valor * factor);
                descripcion.add(String.format(Locale.ROOT, "%s [weapon_mode=share, x%.2f]", entityId, factor));
            } else {
                descripcion.add(entityId + " [weapon_mode=share, sin escalar]");
            }
        } else if (ignorarBase) {
            descripcion.add(entityId + " [weapon_mode=weapon]");
        } else if (ignorarArma) {
            descripcion.add(entityId + " [weapon_mode=mob]");
        }

        return new Resultado(valores, 0.0, descripcion);
    }

    /** weapon_mode efectivo para el ataque: el de la regla si lo define, si no el de la entidad, si no "weapon" (por defecto el arma reemplaza al perfil del mob). */
    private static ModoArma modoArma(AtributosDataType datosEntidad, ReglaDamageType reglaEntidad, boolean resist) {
        if (resist) return ModoArma.ADD; // en resistencia no aplica: siempre se suma
        if (reglaEntidad != null && reglaEntidad.weaponMode().isPresent()) return reglaEntidad.weaponMode().get();
        return datosEntidad != null ? datosEntidad.weaponMode().orElse(ModoArma.WEAPON) : ModoArma.WEAPON;
    }

    /** Un modificador de arma "aporta" si suma (addition) un valor positivo a un atributo de ataque de EWS. */
    private static boolean aportaAtaque(ModificadorAplicado aplicado) {
        AttributeModifier modificador = aplicado.modificador();
        return Atributos.ataqueDe(aplicado.idAtributo()) != null
                && modificador.getOperation() == AttributeModifier.Operation.ADDITION
                && modificador.getAmount() > 0;
    }

    /**
     * Valor base de la entidad para este atributo una vez aplicada su regla (solo cuentan los
     * modificadores "addition" de la regla, igual que en el perfil default de entities).
     */
    private static double baseConRegla(double base, ReglaDamageType regla, ResourceLocation idAtributo, boolean resist) {
        if (regla == null) return base;

        Double valorRegla = null;
        for (Modificador modificador : regla.modifiers()) {
            if (modificador.operacion() != AttributeModifier.Operation.ADDITION || !modificador.atributo().equals(idAtributo)) continue;
            valorRegla = (valorRegla == null ? 0.0 : valorRegla) + modificador.valor();
        }

        if (regla.mode() == ReglaDamageType.Modo.ADD) {
            return base + (valorRegla == null ? 0.0 : valorRegla);
        }
        // REPLACE: el ataque se reemplaza entero (lo que no nombra la regla queda en 0);
        // las resistencias se reemplazan solo si la regla las nombra.
        if (valorRegla != null) return valorRegla;
        return resist ? base : 0.0;
    }

    /** Valor base de la entidad sin lo que aporta su regla: con "replace" en ataque, la regla reemplaza toda la base. */
    private static double baseSinRegla(double base, ReglaDamageType regla) {
        if (regla == null || regla.mode() == ReglaDamageType.Modo.ADD) return base;
        return 0.0;
    }

    /**
     * Aplica el tope al perfil de ataque. La parte de las reglas (valor - resto, por elemento) se escala a 100 si lo
     * pasa; el resto se escala para que el total no pase de {@code maximo}.
     */
    private static void limitarAtaque(Map<Elemento, Double> valores, Map<Elemento, Double> resto, double maximo, List<String> descripcion) {
        Map<Elemento, Double> deReglas = new EnumMap<>(Elemento.class);
        Map<Elemento, Double> sinReglas = new EnumMap<>(Elemento.class);
        double totalReglas = 0.0;
        double totalResto = 0.0;
        for (Elemento elemento : Elemento.values()) {
            double valor = valores.getOrDefault(elemento, 0.0);
            double parteRegla = Math.max(0.0, valor - resto.getOrDefault(elemento, 0.0));
            deReglas.put(elemento, parteRegla);
            sinReglas.put(elemento, valor - parteRegla);
            totalReglas += parteRegla;
            totalResto += Math.max(0.0, valor - parteRegla);
        }

        double factorReglas = totalReglas > TOPE_ATAQUE ? TOPE_ATAQUE / totalReglas : 1.0;
        double libre = Math.max(0.0, maximo - totalReglas * factorReglas);
        double factorResto = totalResto > libre ? libre / totalResto : 1.0;
        if (factorReglas >= 1.0 && factorResto >= 1.0) return;

        for (Elemento elemento : Elemento.values()) {
            double parteResto = sinReglas.get(elemento);
            valores.put(elemento, deReglas.get(elemento) * factorReglas + (parteResto > 0 ? parteResto * factorResto : parteResto));
        }
        if (totalReglas > 0) {
            descripcion.add(String.format(Locale.ROOT, "tope 100 [reglas x%.2f, resto x%.2f]", factorReglas, factorResto));
        } else {
            descripcion.add(String.format(Locale.ROOT, "tope 100 [x%.2f]", factorResto));
        }
    }

    /** Si la regla (de un ítem) reemplaza lo que ese ítem aporta a este atributo. */
    private static boolean reemplaza(ReglaDamageType regla, ResourceLocation idAtributo, boolean resist) {
        if (regla.mode() != ReglaDamageType.Modo.REPLACE || !esDeCategoria(idAtributo, resist)) return false;
        if (!resist) return true;
        for (Modificador modificador : regla.modifiers()) {
            if (modificador.atributo().equals(idAtributo)) return true;
        }
        return false;
    }

    private static boolean esDeCategoria(ResourceLocation idAtributo, boolean resist) {
        return (resist ? Atributos.resistenciaDe(idAtributo) : Atributos.ataqueDe(idAtributo)) != null;
    }

    /** Misma fórmula que {@link AttributeInstance#getValue()}, pero con base y modificadores propios. */
    private static double calcularValor(Attribute atributo, double base, List<AttributeModifier> modificadores) {
        double sumado = base;
        for (AttributeModifier modificador : modificadores) {
            if (modificador.getOperation() == AttributeModifier.Operation.ADDITION) sumado += modificador.getAmount();
        }
        double resultado = sumado;
        for (AttributeModifier modificador : modificadores) {
            if (modificador.getOperation() == AttributeModifier.Operation.MULTIPLY_BASE) resultado += sumado * modificador.getAmount();
        }
        for (AttributeModifier modificador : modificadores) {
            if (modificador.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL) resultado *= 1.0 + modificador.getAmount();
        }
        return atributo.sanitizeValue(resultado);
    }

    private static String describir(ReglaDamageType regla) {
        String texto = regla.tiposTexto() + ", " + (regla.mode() == ReglaDamageType.Modo.ADD ? "add" : "replace");
        if (!regla.keepBonuses()) texto += ", keep_bonuses=false";
        if (regla.weaponMode().isPresent()) texto += ", weapon_mode=" + regla.weaponMode().get().id();
        return texto;
    }
}
