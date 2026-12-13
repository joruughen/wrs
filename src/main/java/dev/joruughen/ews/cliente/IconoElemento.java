package dev.joruughen.ews.cliente;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.atributos.Elemento;
import dev.joruughen.ews.network.IconosDamagePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * Ícono de un elemento o del daño neutral, según {@code [iconos]} de la config del cliente: la textura de un
 * efecto o un ítem. Solo cliente.
 */
public sealed interface IconoElemento {

    /** Dibuja el ícono centrado en (x, y), de {@code lado} px de lado, con un tinte gris y una opacidad. */
    void dibujar(GuiGraphics g, float x, float y, float lado, float color, float alpha);

    static IconoElemento de(Elemento elemento) {
        return Cache.obtener()[elemento.ordinal()];
    }

    static IconoElemento neutral() {
        IconoElemento[] iconos = Cache.obtener();
        return iconos[iconos.length - 1];
    }

    /** @param icono ordinal del Elemento, o {@link IconosDamagePacket#NEUTRAL} */
    static IconoElemento de(byte icono) {
        IconoElemento[] iconos = Cache.obtener();
        return icono >= 0 && icono < iconos.length - 1 ? iconos[icono] : iconos[iconos.length - 1];
    }

    /** La textura de un efecto (atlas de mob_effects). */
    record Efecto(MobEffect efecto) implements IconoElemento {

        /** Lado de la textura de un efecto. */
        private static final int L = 18;

        @Override
        public void dibujar(GuiGraphics g, float x, float y, float lado, float color, float alpha) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getMobEffectTextures().get(efecto);
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x, y, 0);
            pose.scale(lado / L, lado / L, 1f);
            g.blit(-L / 2, -L / 2, 0, L, L, sprite, color, color, color, alpha);
            pose.popPose();
        }
    }

    /**
     * Un ítem, dibujado como en el inventario. Los ítems de bloque se dibujan sin transparencia en vanilla: acá
     * se pasan a la capa translúcida para que también se desvanezcan.
     */
    record Item(ItemStack stack) implements IconoElemento {

        @Override
        public void dibujar(GuiGraphics g, float x, float y, float lado, float color, float alpha) {
            Minecraft mc = Minecraft.getInstance();
            ItemRenderer itemRenderer = mc.getItemRenderer();
            BakedModel modelo = itemRenderer.getModel(stack, mc.level, null, 0);

            // Lo que GuiGraphics tenía pendiente se dibuja antes, para respetar el orden
            g.flush();
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x, y, 150);
            pose.mulPoseMatrix(new Matrix4f().scaling(1f, -1f, 1f));
            pose.scale(lado, lado, lado);

            boolean plano = !modelo.usesBlockLight();
            if (plano) Lighting.setupForFlatItems();
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            RenderSystem.setShaderColor(color, color, color, alpha);
            itemRenderer.render(stack, ItemDisplayContext.GUI, false, pose, tipo -> buffers.getBuffer(translucido(tipo)),
                    0xF000F0, OverlayTexture.NO_OVERLAY, modelo);
            RenderSystem.disableDepthTest();
            buffers.endBatch();
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            if (plano) Lighting.setupFor3DItems();
            pose.popPose();
        }

        private static RenderType translucido(RenderType tipo) {
            return tipo == Sheets.solidBlockSheet() || tipo == Sheets.cutoutBlockSheet()
                    ? Sheets.translucentCullBlockSheet() : tipo;
        }
    }

    /** Íconos ya resueltos (uno por elemento y el neutral al final); se rehacen cuando se recarga la config. */
    final class Cache {
        private static IconoElemento[] iconos;
        private static int generacion = -1;

        private Cache() {
        }

        private static IconoElemento[] obtener() {
            int actual = ConfigCliente.generacionIconos();
            if (iconos == null || generacion != actual) {
                Elemento[] elementos = Elemento.values();
                IconoElemento[] nuevos = new IconoElemento[elementos.length + 1];
                for (Elemento elemento : elementos) {
                    nuevos[elemento.ordinal()] = resolver(ConfigCliente.iconoDe(elemento), elemento.efectoPorDefecto());
                }
                ConfigCliente.Icono neutral = ConfigCliente.iconoNeutral();
                nuevos[elementos.length] = resolver(neutral, ConfigCliente.NEUTRAL_POR_DEFECTO.substring("effect:".length()));
                iconos = nuevos;
                generacion = actual;
            }
            return iconos;
        }

        /** El ícono configurado o, si no existe ese efecto o ítem, el efecto por defecto. */
        private static IconoElemento resolver(@Nullable ConfigCliente.Icono icono, String efectoPorDefecto) {
            if (icono != null) {
                if (icono.item()) {
                    if (ForgeRegistries.ITEMS.containsKey(icono.id())) {
                        return new Item(new ItemStack(ForgeRegistries.ITEMS.getValue(icono.id())));
                    }
                } else {
                    MobEffect efecto = ForgeRegistries.MOB_EFFECTS.getValue(icono.id());
                    if (efecto != null) return new Efecto(efecto);
                }
            }
            return new Efecto(ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(efectoPorDefecto)));
        }
    }
}
