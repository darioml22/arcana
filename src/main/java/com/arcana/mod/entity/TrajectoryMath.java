package com.arcana.mod.entity;

import net.minecraft.world.phys.Vec3;

// Pure geometry of the spell projectile's trajectories: turning, swaying and orbiting. No state
// and no world access, so the server and the client compute the same path from the same inputs.
final class TrajectoryMath {

    //> TURNING
    // Homing and boomerang turn the velocity towards a point, keeping its speed.

    // Below this squared length a vector has no usable direction.
    private static final double EPSILON = 1.0E-7;
    // Vertical component of a unit vector above which it counts as nearly vertical.
    private static final double NEAR_VERTICAL = 0.9;

    private TrajectoryMath() {}

    // Rotates the velocity towards the given direction by at most the given angle, keeping its
    // length. A velocity pointing straight away turns around any perpendicular axis.
    static Vec3 rotateTowards(Vec3 velocity, Vec3 towards, double maxDegrees) {
        double speed = velocity.length();
        if (speed * speed < EPSILON || towards.lengthSqr() < EPSILON) return velocity;

        Vec3 from = velocity.scale(1.0 / speed);
        Vec3 to = towards.normalize();
        double cos = Math.clamp(from.dot(to), -1.0, 1.0);
        double maxRadians = Math.toRadians(maxDegrees);
        if (Math.acos(cos) <= maxRadians) return to.scale(speed);

        Vec3 perpendicular = to.subtract(from.scale(cos));
        if (perpendicular.lengthSqr() < EPSILON) {
            perpendicular = anyPerpendicular(from);
        }
        perpendicular = perpendicular.normalize();
        return from.scale(Math.cos(maxRadians)).add(perpendicular.scale(Math.sin(maxRadians))).scale(speed);
    }

    // Whether the direction to a point is within the given half angle of the velocity. Without a
    // velocity, every direction counts.
    static boolean isWithinCone(Vec3 velocity, Vec3 towards, double halfAngleDegrees) {
        if (velocity.lengthSqr() < EPSILON || towards.lengthSqr() < EPSILON) return true;
        return velocity.normalize().dot(towards.normalize()) >= Math.cos(Math.toRadians(halfAngleDegrees));
    }

    // A unit vector perpendicular to the given one, crossed with the vertical axis unless the
    // direction is close to vertical itself (its vertical component above NEAR_VERTICAL).
    private static Vec3 anyPerpendicular(Vec3 direction) {
        Vec3 axis = Math.abs(direction.y) < NEAR_VERTICAL ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        return direction.cross(axis).normalize();
    }


    //> WAVE
    // A side-to-side sway around the path, as an offset that depends only on the age.

    // Sideways offset at the given age, in blocks.
    static double waveOffset(double amplitude, long age, int periodTicks) {
        return amplitude * Math.sin(2 * Math.PI * age / periodTicks);
    }

    // Horizontal unit vector perpendicular to the velocity: the side the wave sways towards. A
    // vertical velocity has no horizontal side, so a fixed axis is used.
    static Vec3 sideways(Vec3 velocity) {
        Vec3 side = new Vec3(-velocity.z, 0, velocity.x);
        return side.lengthSqr() < EPSILON ? new Vec3(1, 0, 0) : side.normalize();
    }


    //> ORBIT
    // Speed and distance travelled by a projectile that gains speed each tick up to a top speed,
    // in closed form, so the orbit's angle at any age is known without replaying every tick.

    // Speed after the given number of ticks, starting at the launch speed.
    static double speedAfter(double launchSpeed, double acceleration, double topSpeed, long ticks) {
        if (acceleration <= 0 || launchSpeed >= topSpeed) return launchSpeed;
        return Math.min(launchSpeed + acceleration * ticks, topSpeed);
    }

    // Distance travelled in the given number of ticks: each tick first gains speed, then moves.
    static double distanceFlown(double launchSpeed, double acceleration, double topSpeed, long ticks) {
        if (acceleration <= 0 || launchSpeed >= topSpeed) return launchSpeed * ticks;

        // Ticks spent below the top speed: the first tick k at which launch + k * acceleration
        // reaches the top flies at the top speed already.
        long rampTicks = Math.min(ticks, (long) Math.ceil((topSpeed - launchSpeed) / acceleration) - 1);
        double rampDistance = launchSpeed * rampTicks + acceleration * rampTicks * (rampTicks + 1) / 2.0;
        return rampDistance + (ticks - rampTicks) * topSpeed;
    }
}
