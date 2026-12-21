package org.Lyosha008.radlink;

import net.minecraft.world.phys.Vec3;

final class VelocityVector {
    private static final double MIN_LENGTH_SQUARED = 1.0E-12;

    private VelocityVector() {
    }

    static Vec3 normalize(Vec3 vector) {
        double lengthSquared = vector.lengthSqr();
        if (!isFinite(vector) || !Double.isFinite(lengthSquared) || lengthSquared <= MIN_LENGTH_SQUARED) {
            return Vec3.ZERO;
        }
        return vector.scale(1.0 / Math.sqrt(lengthSquared));
    }

    static Vec3 scaleDirection(Vec3 direction, double strength) {
        if (!Double.isFinite(strength)) return Vec3.ZERO;
        return normalize(direction).scale(strength);
    }

    static Vec3 awayFrom(Vec3 point, Vec3 origin, double strength) {
        return scaleDirection(point.subtract(origin), strength);
    }

    static boolean isFinite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }
}