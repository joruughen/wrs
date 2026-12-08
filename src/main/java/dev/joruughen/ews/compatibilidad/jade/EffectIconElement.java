package dev.joruughen.ews.compatibilidad.jade;

import dev.joruughen.ews.cliente.IconosEfecto;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.ui.Element;

/**
 * Elemento de Jade que dibuja el ícono de un efecto (atlas de mob_effects), ocupando
 * el mismo espacio que un ítem a escala 0.75 para no alterar el layout del tooltip.
 */
public class EffectIconElement extends Element {

    private static final int LADO = 12;

    private final MobEffect efecto;

    public EffectIconElement(MobEffect efecto) {
        this.efecto = efecto;
    }

    @Override
    public Vec2 getSize() {
        return new Vec2(LADO + 1, LADO + 1);
    }

    @Override
    public void render(GuiGraphics guiGraphics, float x, float y, float maxX, float maxY) {
        guiGraphics.blit(Math.round(x) + 1, Math.round(y) + 1, 0, LADO, LADO, IconosEfecto.sprite(efecto));
    }
}
