package io.nightbeam.runeborn.core.stat;

import io.nightbeam.runeborn.core.config.ServerConfig;

/**
 * Equip load: heavy armour slows movement and attacks, souls-like style.
 *
 * <p>The load is the wearer's armour points plus armour toughness (the vanilla attribute totals, so modded
 * armour counts too). Up to {@code equipLoadFreeLoad} costs nothing; from there the penalty rises in a straight line
 * to its maximum at {@code equipLoadFullLoad}, and stays there above it. With the defaults, iron and lighter sets are
 * free, full diamond (20 + 8) costs about three quarters of the maximum and full netherite (20 + 12) all of it.
 */
public final class EquipLoad {
    /** How far between the free load and the full load {@code load} sits, from 0 to 1. */
    public static double fraction(double load, double freeLoad, double fullLoad) {
        if (Double.isNaN(load) || load <= freeLoad) {
            return 0;
        }
        if (fullLoad <= freeLoad || load >= fullLoad) {
            return 1;
        }
        return (load - freeLoad) / (fullLoad - freeLoad);
    }

    /** Fraction of movement speed lost (0.08 = 8 % slower); 0 when equip load is off. */
    public static double movementPenalty(double load, ServerConfig cfg) {
        return cfg.equipLoadEnabled
                ? cfg.equipLoadMaxMovementPenalty * fraction(load, cfg.equipLoadFreeLoad, cfg.equipLoadFullLoad)
                : 0;
    }

    /** Fraction of attack speed lost; 0 when equip load is off. */
    public static double attackSpeedPenalty(double load, ServerConfig cfg) {
        return cfg.equipLoadEnabled
                ? cfg.equipLoadMaxAttackSpeedPenalty * fraction(load, cfg.equipLoadFreeLoad, cfg.equipLoadFullLoad)
                : 0;
    }

    private EquipLoad() {
    }
}
