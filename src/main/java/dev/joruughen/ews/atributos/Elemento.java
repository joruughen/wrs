package dev.joruughen.ews.atributos;

import dev.joruughen.ews.ConfigCliente;
import dev.joruughen.ews.data.AtributosData;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Function;

/**
 * Fuente única de verdad para los 13 tipos elementales del mod: id de atributo,
 * color de tooltip, acceso a su valor dentro de {@link AtributosData} e ícono para Jade.
 */
public enum Elemento {
    SLASH("slash", ChatFormatting.WHITE, AtributosData::getSlash, "minecraft:strength"),
    STRIKE("strike", ChatFormatting.WHITE, AtributosData::getStrike, "minecraft:mining_fatigue"),
    PIERCE("pierce", ChatFormatting.WHITE, AtributosData::getPierce, "minecraft:jump_boost"),
    FIRE("fire", ChatFormatting.GOLD, AtributosData::getFire, "minecraft:fire_resistance"),
    ICE("ice", ChatFormatting.DARK_AQUA, AtributosData::getIce, "minecraft:levitation"),
    LIGHTNING("lightning", ChatFormatting.AQUA, AtributosData::getLightning, "minecraft:glowing"),
    NATURE("nature", ChatFormatting.GREEN, AtributosData::getNature, "minecraft:luck"),
    AQUA("aqua", ChatFormatting.BLUE, AtributosData::getAqua, "minecraft:water_breathing"),
    EVOCATION("evocation", ChatFormatting.GRAY, AtributosData::getEvocation, "minecraft:bad_omen"),
    HOLY("holy", ChatFormatting.YELLOW, AtributosData::getHoly, "minecraft:invisibility"),
    BLOOD("blood", ChatFormatting.DARK_RED, AtributosData::getBlood, "minecraft:instant_damage"),
    ENDER("ender", ChatFormatting.DARK_PURPLE, AtributosData::getEnder, "minecraft:night_vision"),
    ELDRITCH("eldritch", ChatFormatting.DARK_GREEN, AtributosData::getEldritch, "minecraft:darkness");

    private final String id;
    private final ChatFormatting color;
    private final Function<AtributosData, Double> valorEn;
    private final String efectoPorDefecto;

    Elemento(String id, ChatFormatting color, Function<AtributosData, Double> valorEn, String efectoPorDefecto) {
        this.id = id;
        this.color = color;
        this.valorEn = valorEn;
        this.efectoPorDefecto = efectoPorDefecto;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    public ChatFormatting color() {
        return color;
    }

    public double valorEn(AtributosData data) {
        return valorEn.apply(data);
    }

    /** Id del efecto cuyo ícono representa al elemento en Jade si la config del cliente no dice otra cosa. */
    public String efectoPorDefecto() {
        return efectoPorDefecto;
    }

    /** Efecto cuyo ícono representa al elemento en Jade: el de la config del cliente o, si no existe, el por defecto. */
    public MobEffect icono() {
        ResourceLocation configurado = ConfigCliente.iconoDe(this);
        MobEffect efecto = configurado != null ? ForgeRegistries.MOB_EFFECTS.getValue(configurado) : null;
        return efecto != null ? efecto : ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(efectoPorDefecto));
    }
}
