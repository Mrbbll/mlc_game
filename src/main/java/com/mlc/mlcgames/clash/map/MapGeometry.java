package com.mlc.mlcgames.clash.map;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/** 相对地图 origin 的几何值对象集合。 */
public final class MapGeometry {
    private MapGeometry() {}

    public enum Axis {
        X, Z;

        public static Axis parse(String raw) {
            if (raw == null) return Z;
            return "X".equalsIgnoreCase(raw.trim()) ? X : Z;
        }
    }

    public record RelPos(double x, double y, double z) {
        public Location toWorld(World world, RelPos origin) {
            return new Location(world, origin.x + x, origin.y + y, origin.z + z);
        }

        public static RelPos fromWorld(Location loc, RelPos origin) {
            return new RelPos(loc.getX() - origin.x, loc.getY() - origin.y, loc.getZ() - origin.z);
        }

        public RelPos mirror(Axis axis, double riverCenter) {
            return axis == Axis.Z
                    ? new RelPos(x, y, 2.0 * riverCenter - z)
                    : new RelPos(2.0 * riverCenter - x, y, z);
        }

        public RelPos add(double dx, double dy, double dz) {
            return new RelPos(x + dx, y + dy, z + dz);
        }

        public double distanceXZ(RelPos other) {
            double dx = x - other.x;
            double dz = z - other.z;
            return Math.hypot(dx, dz);
        }
    }

    public record SpawnPos(double x, double y, double z, float yaw, float pitch) {
        public Location toWorld(World world, RelPos origin) {
            return new Location(world, origin.x + x, origin.y + y, origin.z + z, yaw, pitch);
        }

        public SpawnPos mirror(Axis axis, double riverCenter) {
            if (axis == Axis.Z) {
                float flippedYaw = normalizeYaw(180.0f - yaw);
                return new SpawnPos(x, y, 2.0 * riverCenter - z, flippedYaw, pitch);
            } else {
                float flippedYaw = normalizeYaw(-yaw);
                return new SpawnPos(2.0 * riverCenter - x, y, z, flippedYaw, pitch);
            }
        }

        private static float normalizeYaw(float y) {
            float r = y % 360.0f;
            if (r >= 180.0f) r -= 360.0f;
            if (r < -180.0f) r += 360.0f;
            return r;
        }
    }

    public record Box2D(double minX, double minZ, double maxX, double maxZ, double topY) {
        public Box2D(double minX, double minZ, double maxX, double maxZ) {
            this(minX, minZ, maxX, maxZ, 0.0);
        }

        public Box2D {
            if (minX > maxX) {
                double t = minX;
                minX = maxX;
                maxX = t;
            }
            if (minZ > maxZ) {
                double t = minZ;
                minZ = maxZ;
                maxZ = t;
            }
        }

        public boolean contains(double relX, double relZ) {
            return relX >= minX && relX <= maxX && relZ >= minZ && relZ <= maxZ;
        }

        public boolean contains(double relX, double relZ, double margin) {
            return relX + margin >= minX && relX - margin <= maxX
                    && relZ + margin >= minZ && relZ - margin <= maxZ;
        }

        public Box2D mirror(Axis axis, double riverCenter) {
            if (axis == Axis.Z) {
                return new Box2D(minX, 2.0 * riverCenter - maxZ, maxX, 2.0 * riverCenter - minZ, topY);
            }
            return new Box2D(2.0 * riverCenter - maxX, minZ, 2.0 * riverCenter - minX, maxZ, topY);
        }
    }

    public record Box3D(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        public Box3D {
            if (minX > maxX) { double t = minX; minX = maxX; maxX = t; }
            if (minY > maxY) { double t = minY; minY = maxY; maxY = t; }
            if (minZ > maxZ) { double t = minZ; minZ = maxZ; maxZ = t; }
        }

        public boolean contains(double relX, double relY, double relZ) {
            return relX >= minX && relX <= maxX
                    && relY >= minY && relY <= maxY
                    && relZ >= minZ && relZ <= maxZ;
        }

        public boolean containsXZ(double relX, double relZ, double pad) {
            return relX >= minX - pad && relX <= maxX + pad
                    && relZ >= minZ - pad && relZ <= maxZ + pad;
        }

        public Box2D toBox2D() {
            return new Box2D(minX, minZ, maxX, maxZ, maxY);
        }

        public RelPos center() {
            return new RelPos((minX + maxX) * 0.5, (minY + maxY) * 0.5, (minZ + maxZ) * 0.5);
        }

        public BoundingBox toWorldBoundingBox(RelPos origin) {
            return new BoundingBox(
                    origin.x + minX, origin.y + minY, origin.z + minZ,
                    origin.x + maxX, origin.y + maxY, origin.z + maxZ
            );
        }

        public Box3D mirror(Axis axis, double riverCenter) {
            if (axis == Axis.Z) {
                return new Box3D(minX, minY, 2.0 * riverCenter - maxZ, maxX, maxY, 2.0 * riverCenter - minZ);
            }
            return new Box3D(2.0 * riverCenter - maxX, minY, minZ, 2.0 * riverCenter - minX, maxY, maxZ);
        }
    }
}
