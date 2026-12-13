package dev.joruughen.ews.compatibilidad.jade;

import dev.joruughen.ews.cliente.IconoElemento;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.ui.Element;

/**
 * Elemento de Jade que dibuja el ícono de un elemento (efecto o ítem), ocupando el mismo espacio que un ítem a
 * escala 0.75 para no alterar el layout del tooltip.
 */
public class IconoElement extends Element {

    private static final int LADO = 12;

    private final IconoElemento icono;

    public IconoElement(IconoElemento icono) {
        this.icono = icono;
    }

    @Override
    public Vec2 getSize() {
        return new Vec2(LADO + 1, LADO + 1);
    }

    @Override
    public void render(GuiGraphics guiGraphics, float x, float y, float maxX, float maxY) {
        icono.dibujar(guiGraphics, Math.round(x) + 1 + LADO / 2f, Math.round(y) + 1 + LADO / 2f, LADO, 1f, 1f);
    }
}
