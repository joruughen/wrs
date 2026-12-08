package dev.joruughen.ews.cliente;

import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.atributos.Elemento;
import dev.joruughen.ews.network.IconosDamagePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.effect.MobEffect;

/** Sprites (del atlas de mob_effects) de los íconos de elementos y del daño neutral. Solo cliente. */
public final class IconosEfecto {

    private static final Elemento[] ELEMENTOS = Elemento.values();

    private IconosEfecto() {
    }

    public static TextureAtlasSprite sprite(MobEffect efecto) {
        return Minecraft.getInstance().getMobEffectTextures().get(efecto);
    }

    /** @param icono ordinal del Elemento, o {@link IconosDamagePacket#NEUTRAL} */
    public static MobEffect efecto(byte icono) {
        if (icono >= 0 && icono < ELEMENTOS.length) return ELEMENTOS[icono].icono();
        return ConfigCliente.efectoNeutral();
    }
}
