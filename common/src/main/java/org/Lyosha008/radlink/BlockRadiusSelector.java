package org.Lyosha008.radlink;

final class BlockRadiusSelector {
    static final double MAX_RADIUS = 12.0;
    static final int MAX_BLOCKS = 256;

    private BlockRadiusSelector() {
    }

    static boolean isValidRadius(double radius) {
        return Double.isFinite(radius) && radius > 0.0 && radius <= MAX_RADIUS;
    }

    static boolean isWithinRadius(double centerX, double centerY, double centerZ,
                                  double blockCenterX, double blockCenterY, double blockCenterZ, double radius) {
        if (!isValidRadius(radius)) return false;
        double deltaX = blockCenterX - centerX;
        double deltaY = blockCenterY - centerY;
        double deltaZ = blockCenterZ - centerZ;
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ <= radius * radius;
    }
}