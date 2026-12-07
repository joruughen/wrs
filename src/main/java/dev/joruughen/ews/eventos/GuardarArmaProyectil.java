package dev.joruughen.ews.eventos;

import dev.joruughen.ews.Ews;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Cuando un jugador lanza un proyectil (flecha, tridente, lanza...), guarda en el proyectil el arma que
 * tenía en la mano en ese momento. Al impactar, {@link CalcularDamage} usa esa arma en lugar de lo que el
 * jugador tenga en la mano entonces: un tridente lanzado ya no está en el inventario, y con un arco se
 * puede cambiar de ítem mientras la flecha vuela. Los mobs no se tocan: no pierden el arma al lanzarla.
 *
 * <p>El arma guardada cuenta como la de la mano principal. Si se lanzó con la mano secundaria, esa mano cuenta
 * como vacía para ese golpe (el arma "pasó" a la principal), para no contarla dos veces.
 */
@Mod.EventBusSubscriber(
        modid = Ews.MODID,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class GuardarArmaProyectil {

    private static final String CLAVE = Ews.MODID + ":arma_lanzamiento";
    private static final String CLAVE_ITEM = "item";
    private static final String CLAVE_DUENO = "dueno";
    private static final String CLAVE_MANO_SECUNDARIA = "mano_secundaria";

    /** El arma con la que se lanzó el proyectil y la mano con la que se lanzó. */
    public record ArmaGuardada(ItemStack arma, InteractionHand mano) {
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        // Solo al crearse: al cargar el chunk el proyectil ya trae su arma guardada en los datos persistentes
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) return;
        if (!(event.getEntity() instanceof Projectile proyectil)) return;
        if (!(proyectil.getOwner() instanceof Player jugador)) return;

        CompoundTag datos = proyectil.getPersistentData();
        if (datos.contains(CLAVE)) return;

        InteractionHand mano = manoDelLanzamiento(jugador);
        ItemStack arma = jugador.getItemInHand(mano);
        if (arma.isEmpty()) return;

        CompoundTag guardado = new CompoundTag();
        guardado.put(CLAVE_ITEM, arma.copyWithCount(1).save(new CompoundTag()));
        guardado.putUUID(CLAVE_DUENO, jugador.getUUID());
        if (mano == InteractionHand.OFF_HAND) guardado.putBoolean(CLAVE_MANO_SECUNDARIA, true);
        datos.put(CLAVE, guardado);
    }

    /**
     * La mano con la que se lanzó el proyectil. Arcos, tridentes y lanzas se lanzan al soltar el clic, así que
     * el jugador todavía está "usando" el ítem (el proyectil se crea antes de quitarlo del inventario). Una
     * ballesta cargada se dispara con un clic sin "usarla": se busca la mano que tiene una ballesta cargada
     * (sigue cargada mientras se crean sus proyectiles). Si no, la mano principal.
     */
    private static InteractionHand manoDelLanzamiento(Player jugador) {
        if (jugador.isUsingItem()) return jugador.getUsedItemHand();
        if (ballestaCargada(jugador.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (ballestaCargada(jugador.getOffhandItem())) return InteractionHand.OFF_HAND;
        return InteractionHand.MAIN_HAND;
    }

    private static boolean ballestaCargada(ItemStack stack) {
        return stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    /**
     * El arma guardada en el proyectil que causó este daño, o null si no hay: el daño no vino de un proyectil,
     * el proyectil no guardó arma (lo lanzó un mob, un dispensador o existía antes de esta versión) o el
     * atacante ya no es el jugador que lo lanzó.
     */
    @Nullable
    public static ArmaGuardada armaGuardada(DamageSource source, @Nullable LivingEntity atacante) {
        if (!(atacante instanceof Player)) return null;
        if (!(source.getDirectEntity() instanceof Projectile proyectil)) return null;

        CompoundTag datos = proyectil.getPersistentData();
        if (!datos.contains(CLAVE, Tag.TAG_COMPOUND)) return null;

        CompoundTag guardado = datos.getCompound(CLAVE);
        if (!guardado.hasUUID(CLAVE_DUENO) || !guardado.getUUID(CLAVE_DUENO).equals(atacante.getUUID())) return null;

        ItemStack arma = ItemStack.of(guardado.getCompound(CLAVE_ITEM));
        if (arma.isEmpty()) return null;
        return new ArmaGuardada(arma, guardado.getBoolean(CLAVE_MANO_SECUNDARIA) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
    }
}
