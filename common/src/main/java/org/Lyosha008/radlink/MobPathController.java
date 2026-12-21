package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class MobPathController {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final int MAX_WAYPOINTS = 512;
    private static final long MAX_WAYPOINT_TICKS = 1200L;
    private static final double ARRIVAL_DISTANCE_SQR = 0.64D;
    private static final double DIRECT_ARRIVAL_DISTANCE_SQR = 0.04D;
    private static final double NAVIGATION_ARRIVAL_DISTANCE_SQR = 2.25D;
    private static final Map<Mob, ScriptedPathGoal> GOALS = new IdentityHashMap<>();
    private static final Map<Mob, PendingPath> PENDING_PATHS = new IdentityHashMap<>();

    private MobPathController() {
    }

    public static boolean start(Mob mob, JsonObject settings, boolean canMove, GoalInstaller goalInstaller) {
        if (mob == null || settings == null || goalInstaller == null || !settings.has("path")) {
            return false;
        }
        if (mob.level().isClientSide || !mob.isAlive()) {
            return false;
        }
        if (!canMove) {
            LOGGER.warn("Cannot assign a scripted path to {} because can_move is false", mob.getType());
            return false;
        }

        double speed = settings.has("speed") ? readNumber(settings.get("speed"), Double.NaN) : 0.25D;
        if (!Double.isFinite(speed) || speed <= 0.0D) {
            LOGGER.warn("Ignoring mob path for {} because speed must be a positive finite number", mob.getType());
            return false;
        }

        AfterPath afterPath = AfterPath.from(settings.has("after_path")
            ? settings.get("after_path") : null);
        if (shouldWaitForGround(mob)) {
            PENDING_PATHS.put(mob, new PendingPath(settings, speed, afterPath, mob.level().getGameTime(), goalInstaller));
            return true;
        }
        PENDING_PATHS.remove(mob);
        return startPath(mob, settings, speed, afterPath, goalInstaller);
    }

    private static boolean startPath(Mob mob, JsonObject settings, double speed, AfterPath afterPath,
                                     GoalInstaller goalInstaller) {
        boolean directMovement = usesDirectDirectionMovement(settings.get("path"));
        List<Vec3> path = parsePath(mob, settings.get("path"));
        if (path.isEmpty()) {
            return false;
        }

        ScriptedPathGoal goal = GOALS.get(mob);
        if (goal == null) {
            goal = new ScriptedPathGoal(mob);
            GOALS.put(mob, goal);
            goalInstaller.addGoal(mob, goal);
        }
        goal.begin(path, speed, afterPath, directMovement);
        return true;
    }

    private static boolean usesDirectDirectionMovement(JsonElement pathElement) {
        if (pathElement == null || !pathElement.isJsonPrimitive()
            || !pathElement.getAsJsonPrimitive().isString()) {
            return false;
        }
        String path = pathElement.getAsString();
        return path.chars().map(Character::toLowerCase).noneMatch(direction -> direction == 'u' || direction == 'd');
    }

    public static void tick() {
        Iterator<Map.Entry<Mob, PendingPath>> pendingIterator = PENDING_PATHS.entrySet().iterator();
        while (pendingIterator.hasNext()) {
            Map.Entry<Mob, PendingPath> entry = pendingIterator.next();
            Mob mob = entry.getKey();
            PendingPath pending = entry.getValue();
            if (mob.isRemoved() || !mob.isAlive()) {
                pendingIterator.remove();
            } else if (!shouldWaitForGround(mob)) {
                pendingIterator.remove();
                startPath(mob, pending.settings(), pending.speed(), pending.afterPath(), pending.goalInstaller());
            } else if (mob.level().getGameTime() - pending.startedAt() > MAX_WAYPOINT_TICKS) {
                LOGGER.warn("Ignoring scripted path for {} because it did not reach ground within {} ticks",
                    mob.getType(), MAX_WAYPOINT_TICKS);
                pendingIterator.remove();
            }
        }

        Iterator<Map.Entry<Mob, ScriptedPathGoal>> iterator = GOALS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Mob, ScriptedPathGoal> entry = iterator.next();
            Mob mob = entry.getKey();
            if (mob.isRemoved() || !mob.isAlive()) {
                mob.getNavigation().stop();
                iterator.remove();
            } else {
                entry.getValue().holdPosition();
            }
        }
    }

    private static boolean shouldWaitForGround(Mob mob) {
        return !(mob.getNavigation() instanceof FlyingPathNavigation)
            && !mob.onGround()
            && !mob.isInWater();
    }

    private static boolean hasReachedNavigationWaypoint(Vec3 position, Vec3 target) {
        double deltaX = position.x - target.x;
        double deltaY = position.y - target.y;
        double deltaZ = position.z - target.z;
        return deltaX * deltaX + deltaZ * deltaZ <= NAVIGATION_ARRIVAL_DISTANCE_SQR
            && Math.abs(deltaY) <= 1.0D;
    }

    private static List<Vec3> parsePath(Entity entity, JsonElement pathElement) {
        List<Vec3> path = new ArrayList<>();
        if (pathElement == null || pathElement.isJsonNull()) {
            return path;
        }

        if (pathElement.isJsonPrimitive() && pathElement.getAsJsonPrimitive().isString()) {
            return parseDirectionPath(entity, pathElement.getAsString());
        }

        if (pathElement.isJsonObject()) {
            Vec3 point = parseWaypoint(pathElement);
            if (point != null) {
                path.add(point);
            } else {
                LOGGER.warn("Ignoring mob path: waypoint objects must contain numeric x, y, and z coordinates");
            }
            return path;
        }

        if (!pathElement.isJsonArray()) {
            LOGGER.warn("Ignoring mob path: expected a direction string or an array of coordinates");
            return path;
        }

        JsonArray points = pathElement.getAsJsonArray();
        if (isCoordinateTriple(points)) {
            Vec3 point = parseWaypoint(pathElement);
            if (point != null) {
                path.add(point);
            }
            return path;
        }

        if (points.size() > MAX_WAYPOINTS) {
            LOGGER.warn("Ignoring mob path with {} waypoints; the maximum is {}", points.size(), MAX_WAYPOINTS);
            return path;
        }

        for (JsonElement pointElement : points) {
            Vec3 point = parseWaypoint(pointElement);
            if (point == null) {
                LOGGER.warn("Ignoring mob path: every waypoint must contain three finite coordinates");
                return List.of();
            }
            path.add(point);
        }
        return path;
    }

    private static List<Vec3> parseDirectionPath(Entity entity, String pathString) {
        return parseDirectionPath(
            entity.blockPosition().getX(),
            entity.blockPosition().getY(),
            entity.blockPosition().getZ(),
            pathString
        );
    }

    static List<Vec3> parseDirectionPath(int startX, int startY, int startZ, String pathString) {
        List<Vec3> path = new ArrayList<>();
        if (pathString == null || pathString.isBlank()) {
            return path;
        }

        double x = startX;
        int y = startY;
        double z = startZ;
        int totalSteps = 0;
        double previousStepX = 0;
        int previousStepY = 0;
        double previousStepZ = 0;
        boolean hasPreviousDirection = false;
        int index = 0;
        while (index < pathString.length()) {
            char current = pathString.charAt(index);
            if (Character.isWhitespace(current) || current == ',') {
                index++;
                continue;
            }

            int repeat = 1;
            if (Character.isDigit(current)) {
                int numberStart = index;
                while (index < pathString.length() && Character.isDigit(pathString.charAt(index))) {
                    index++;
                }
                if (index >= pathString.length() || Character.toLowerCase(pathString.charAt(index)) != 'x') {
                    LOGGER.warn("Ignoring invalid direction path '{}': repeat counts must use the NxDirection form", pathString);
                    return List.of();
                }
                try {
                    repeat = Integer.parseInt(pathString.substring(numberStart, index));
                } catch (NumberFormatException exception) {
                    LOGGER.warn("Ignoring invalid direction path '{}': repeat count is too large", pathString);
                    return List.of();
                }
                index++;
            }

            if (repeat < 1 || repeat > MAX_WAYPOINTS - totalSteps || index >= pathString.length()) {
                LOGGER.warn("Ignoring invalid or oversized direction path '{}'; maximum is {} steps", pathString, MAX_WAYPOINTS);
                return List.of();
            }

            char direction = Character.toLowerCase(pathString.charAt(index++));
            double stepX = 0;
            int stepY = 0;
            double stepZ = 0;
            switch (direction) {
                case 'l' -> stepX = -1;
                case 'r' -> stepX = 1;
                case 'u' -> stepY = 1;
                case 'd' -> stepY = -1;
                case 'f' -> stepZ = -1;
                case 'b' -> stepZ = 1;
                default -> {
                    LOGGER.warn("Ignoring invalid direction path '{}': unsupported direction '{}'", pathString, direction);
                    return List.of();
                }
            }

            if (hasPreviousDirection
                && (previousStepX != stepX || previousStepY != stepY || previousStepZ != stepZ)) {
                path.add(new Vec3(x + 0.5D, y, z + 0.5D));
            }
            previousStepX = stepX;
            previousStepY = stepY;
            previousStepZ = stepZ;
            hasPreviousDirection = true;

            for (int step = 0; step < repeat; step++) {
                x += stepX;
                y += stepY;
                z += stepZ;
            }
            totalSteps += repeat;
        }
        if (hasPreviousDirection) {
            path.add(new Vec3(x + 0.5D, y, z + 0.5D));
        }
        return path;
    }

    private static boolean isCoordinateTriple(JsonArray array) {
        if (array.size() != 3) {
            return false;
        }
        for (JsonElement element : array) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
                return false;
            }
        }
        return true;
    }

    private static Vec3 parseWaypoint(JsonElement element) {
        try {
            double x;
            double y;
            double z;
            if (element.isJsonArray()) {
                JsonArray coordinates = element.getAsJsonArray();
                if (!isCoordinateTriple(coordinates)) {
                    return null;
                }
                x = readNumber(coordinates.get(0), Double.NaN);
                y = readNumber(coordinates.get(1), Double.NaN);
                z = readNumber(coordinates.get(2), Double.NaN);
            } else if (element.isJsonObject()) {
                JsonObject coordinates = element.getAsJsonObject();
                if (!coordinates.has("x") || !coordinates.has("y") || !coordinates.has("z")) {
                    return null;
                }
                x = readNumber(coordinates.get("x"), Double.NaN);
                y = readNumber(coordinates.get("y"), Double.NaN);
                z = readNumber(coordinates.get("z"), Double.NaN);
            } else {
                return null;
            }

            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                ? new Vec3(x, y, z) : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static double readNumber(JsonElement element, double fallback) {
        try {
            if (element != null && element.isJsonPrimitive()) {
                if (element.getAsJsonPrimitive().isNumber()) {
                    return element.getAsDouble();
                }
                if (element.getAsJsonPrimitive().isString()) {
                    return Double.parseDouble(element.getAsString());
                }
            }
        } catch (RuntimeException ignored) {
        }
        return fallback;
    }

    private enum AfterPath {
        STOP,
        WANDER,
        LOOP;

        static AfterPath from(JsonElement element) {
            if (element == null || !element.isJsonPrimitive()) {
                return STOP;
            }
            return switch (element.getAsString().toLowerCase(java.util.Locale.ROOT)) {
                case "wander" -> WANDER;
                case "loop" -> LOOP;
                default -> STOP;
            };
        }
    }

    @FunctionalInterface
    public interface GoalInstaller {
        void addGoal(Mob mob, Goal goal);
    }

    private record PendingPath(JsonObject settings, double speed, AfterPath afterPath, long startedAt,
                               GoalInstaller goalInstaller) {
    }

    private static final class ScriptedPathGoal extends Goal {
        private final Mob mob;
        private List<Vec3> path = List.of();
        private double speed;
        private AfterPath afterPath = AfterPath.STOP;
        private int currentIndex;
        private long waypointStartedAt;
        private boolean pathIssued;
        private boolean active;
        private boolean holdingPosition;
        private boolean wasNoAi;
        private boolean directMovement;

        private ScriptedPathGoal(Mob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private void begin(List<Vec3> path, double speed, AfterPath afterPath, boolean directMovement) {
            if (!active) {
                wasNoAi = mob.isNoAi();
            }
            mob.setNoAi(false);
            mob.getNavigation().stop();
            this.path = path;
            this.speed = speed;
            this.afterPath = afterPath;
            this.currentIndex = 0;
            this.pathIssued = false;
            this.active = true;
            this.holdingPosition = false;
            this.directMovement = directMovement;
            this.waypointStartedAt = mob.level().getGameTime();
        }

        @Override
        public boolean canUse() {
            return (active || holdingPosition) && !mob.isNoAi();
        }

        @Override
        public boolean canContinueToUse() {
            return (active || holdingPosition) && !mob.isNoAi();
        }

        @Override
        public void start() {
            if (active) {
                issueNextPath();
            }
        }

        @Override
        public void tick() {
            if (!active) {
                return;
            }

            if (directMovement) {
                tickDirectPath();
                return;
            }

            PathNavigation navigation = mob.getNavigation();
            if (!pathIssued) {
                issueNextPath();
                return;
            }
            if (mob.level().getGameTime() - waypointStartedAt > MAX_WAYPOINT_TICKS) {
                fail("timed out while navigating to waypoint " + currentIndex);
                return;
            }
            if (!navigation.isDone()) {
                return;
            }

            Vec3 target = path.get(currentIndex);
            if (!hasReachedNavigationWaypoint(mob.position(), target)) {
                fail("could not reach waypoint " + currentIndex);
                return;
            }
            currentIndex++;
            pathIssued = false;
            issueNextPath();
        }

        @Override
        public void stop() {
            if (active) {
                mob.getNavigation().stop();
                mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0D);
                pathIssued = false;
            }
        }

        private void tickDirectPath() {
            if (mob.level().getGameTime() - waypointStartedAt > MAX_WAYPOINT_TICKS) {
                fail("timed out while following waypoint " + currentIndex);
                return;
            }

            while (active) {
                if (currentIndex >= path.size()) {
                    if (afterPath == AfterPath.LOOP) {
                        if (path.stream().noneMatch(point -> mob.position().distanceToSqr(point)
                            > DIRECT_ARRIVAL_DISTANCE_SQR)) {
                            LOGGER.warn("Stopping a looping mob path for {} because all waypoints are at its current position", mob.getType());
                            finish(AfterPath.WANDER);
                            return;
                        }
                        currentIndex = 0;
                        waypointStartedAt = mob.level().getGameTime();
                    } else {
                        finish(afterPath);
                        return;
                    }
                }

                Vec3 target = path.get(currentIndex);
                if (mob.position().distanceToSqr(target) <= DIRECT_ARRIVAL_DISTANCE_SQR) {
                    currentIndex++;
                    waypointStartedAt = mob.level().getGameTime();
                    continue;
                }

                mob.getNavigation().stop();
                mob.getMoveControl().setWantedPosition(target.x, target.y, target.z, speed);
                return;
            }
        }

        private void issueNextPath() {
            PathNavigation navigation = mob.getNavigation();
            while (active) {
                if (currentIndex >= path.size()) {
                    if (afterPath == AfterPath.LOOP) {
                        if (path.stream().noneMatch(point -> mob.position().distanceToSqr(point) > ARRIVAL_DISTANCE_SQR)) {
                            LOGGER.warn("Stopping a looping mob path for {} because all waypoints are at its current position", mob.getType());
                            finish(AfterPath.WANDER);
                            return;
                        }
                        currentIndex = 0;
                    } else {
                        finish(afterPath);
                        return;
                    }
                }

                Vec3 target = path.get(currentIndex);
                if (mob.position().distanceToSqr(target) <= ARRIVAL_DISTANCE_SQR) {
                    currentIndex++;
                    continue;
                }

                if (!navigation.moveTo(target.x, target.y, target.z, speed)) {
                    fail("Minecraft could not create a path to waypoint " + currentIndex);
                    return;
                }
                pathIssued = true;
                waypointStartedAt = mob.level().getGameTime();
                return;
            }
        }

        private void fail(String reason) {
            LOGGER.warn("Stopping scripted path for {}: {}", mob.getType(), reason);
            finish(afterPath == AfterPath.STOP ? AfterPath.STOP : AfterPath.WANDER);
        }

        private void finish(AfterPath result) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0D);
            active = false;
            pathIssued = false;
            holdingPosition = result == AfterPath.STOP;
            mob.setNoAi(wasNoAi);
        }

        private void holdPosition() {
            if (!holdingPosition) {
                return;
            }
            mob.getNavigation().stop();
            mob.setJumping(false);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0D);
        }
    }
}