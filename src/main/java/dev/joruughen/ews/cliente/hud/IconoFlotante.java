package dev.joruughen.ews.cliente.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.joruughen.ews.cliente.IconosEfecto;
import dev.joruughen.ews.network.IconosDamagePacket.Efectividad;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/**
 * Un ícono que sube a velocidad constante, ondulando levemente, y se desvanece. Las coordenadas del carril
 * (centro, dispersión, y0, recorrido, sway) las da el HUD en cada frame, así un cambio de tamaño de ventana
 * o de GUI se aplica también a los íconos que ya están en vuelo.
 */
class IconoFlotante {

    private static final int VIDA = 30;
    private static final int DURACION_PULSO = 5;
    /** Fracción de la vida a partir de la cual el ícono empieza a desvanecerse. */
    private static final float INICIO_FADE = 0.35f;
    /** Lado de la textura de un efecto; el ícono se dibuja en este espacio y se escala. */
    private static final int L = 18;

    final byte icono;
    private final float fraccion;
    private final Efectividad efectividad;
    private final int vida;
    private final float fase;
    private final float sentido;
    /** Dónde nace dentro del carril, de -1 (izquierda) a 1 (derecha). */
    private final float desplazamiento;
    /** Multiplicador de tamaño según la resistencia del jugador a ese elemento (ver {@link #modificadorResistencia}). */
    private final float modificador;

    int edad;
    private int edadPulso = -100;

    IconoFlotante(byte icono, float fraccion, Efectividad efectividad, float modificador, float fase, float sentido,
                  float desplazamiento) {
        this.icono = icono;
        this.fraccion = fraccion;
        this.efectividad = efectividad;
        this.fase = fase;
        this.sentido = sentido;
        this.desplazamiento = desplazamiento;
        this.modificador = modificador;
        this.vida = efectividad == Efectividad.INMUNE ? Math.round(VIDA * 0.6f) : VIDA;
    }

    boolean muerto() {
        return edad >= vida;
    }

    /** El mismo ícono volvió a salir casi a la vez (ticks de fuego, varios golpes juntos): en vez de otro, "late". */
    void pulso() {
        edadPulso = edad;
    }

    void render(GuiGraphics g, float partialTick, float centro, float dispersion, float y0, float recorrido,
                float sway, float tamano) {
        float edadExacta = edad + partialTick;
        float t = Mth.clamp(edadExacta / vida, 0f, 1f);
        boolean debilidad = efectividad == Efectividad.DEBILIDAD;

        float y = y0 - recorrido * t;
        // Ondulación suave: menos de una oscilación completa en todo el recorrido
        float x = centro + dispersion * desplazamiento
                + sway * sentido * Mth.sin(Mth.TWO_PI * 0.8f * t + fase) * (0.4f + 0.6f * t);

        float alpha;
        if (t < 0.08f) alpha = t / 0.08f;
        else if (t > INICIO_FADE) alpha = 1f - smoothstep((t - INICIO_FADE) / (1f - INICIO_FADE));
        else alpha = 1f;

        float escala;
        if (t < 0.15f) escala = 0.5f + 0.5f * easeOutBack(t / 0.15f, debilidad ? 5.6f : 3.4f);
        else escala = 1f - 0.15f * ((t - 0.15f) / 0.85f);

        float edadDesdePulso = edadExacta - edadPulso;
        if (edadDesdePulso < DURACION_PULSO) escala *= 1f + 0.25f * (1f - edadDesdePulso / DURACION_PULSO);

        dibujar(g, icono, efectividad, fraccion, x, y, tamano * escala * modificador, alpha);
    }

    /**
     * Tamaño del ícono del daño recibido según tu resistencia a ese elemento: crece de forma lineal con la
     * debilidad hasta x1.5 en -50 y se achica con la resistencia hasta x0.5 en +50.
     */
    static float modificadorResistencia(float resistencia) {
        return Mth.clamp(1f - resistencia / 100f, 0.5f, 1.5f);
    }

    /** Tamaño según la efectividad, para el daño hecho: debilidad más grande, resistido más chico. */
    static float escalaEfectividad(Efectividad efectividad) {
        return switch (efectividad) {
            case DEBILIDAD -> 1.25f;
            case RESISTIDO -> 0.85f;
            default -> 1f;
        };
    }

    /**
     * Dibuja el ícono centrado en (x, y) con el color de su efectividad: resistido apagado, inmune gris y
     * translúcido. Cuanto mayor la fracción del golpe, más grande. El tamaño por efectividad lo pone quien llama.
     */
    static void dibujar(GuiGraphics g, byte icono, Efectividad efectividad, float fraccion, float x, float y,
                        float tamano, float alpha) {
        float color = 1f;
        switch (efectividad) {
            case RESISTIDO -> color = 0.75f;
            case INMUNE -> {
                color = 0.55f;
                alpha *= 0.7f;
            }
            default -> {
            }
        }
        float escala = 0.8f + 0.4f * Mth.clamp(fraccion, 0f, 1f);

        if (alpha <= 0.01f) return;

        TextureAtlasSprite sprite = IconosEfecto.sprite(IconosEfecto.efecto(icono));
        float escalaSprite = tamano * escala / L;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(escalaSprite, escalaSprite, 1f);
        g.blit(-L / 2, -L / 2, 0, L, L, sprite, color, color, color, alpha);
        pose.popPose();
    }

    private static float easeOutBack(float t, float s) {
        float u = t - 1f;
        return 1f + (s + 1f) * u * u * u + s * u * u;
    }

    static float smoothstep(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
