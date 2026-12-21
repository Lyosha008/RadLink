package org.Lyosha008.radlink;

final class EntityRadiusSelector {
    static final double MAX_RADIUS = 64.0;
    static final int MAX_TARGETS = 256;

    private EntityRadiusSelector() {
    }

    static boolean isValidRadius(double radius) {
        return Double.isFinite(radius) && radius > 0.0 && radius <= MAX_RADIUS;
    }

    static boolean isWithinRadius(double centerX, double centerY, double centerZ,
                                  double targetX, double targetY, double targetZ, double radius) {
        if (!isValidRadius(radius)) return false;
        double deltaX = targetX - centerX;
        double deltaY = targetY - centerY;
        double deltaZ = targetZ - centerZ;
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ <= radius * radius;
    }
}