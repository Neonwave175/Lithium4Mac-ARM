package net.caffeinemc.mods.lithium.common.entity.pushable;

import jdk.incubator.vector.DoubleVector;
import jdk.incubator.vector.VectorOperators;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/** An ordered copy of the primitive bounds in a crowded entity section. */
public final class CollisionBounds {
    public static final int MIN_ENTITIES = 64;
    public static final int MASK_ENTITIES = Long.SIZE;
    private static final int DENSITY_SAMPLE = 8;

    private static final boolean ENABLED = "aarch64".equals(System.getProperty("os.arch"))
            && ModuleLayer.boot().findModule("jdk.incubator.vector").isPresent()
            && !"false".equalsIgnoreCase(System.getProperty("lithium.simd.entityCollision"));
    private static volatile boolean used;

    private final Entity[] entities;
    private final double[] minX, minY, minZ, maxX, maxY, maxZ;
    private final boolean[] customBoxes;
    private int customBoxCount;
    private int revision;
    private boolean attached = true;

    private CollisionBounds(Entity[] entities) {
        this.entities = entities;
        int paddedSize = entities.length + 1;
        this.minX = new double[paddedSize];
        this.minY = new double[paddedSize];
        this.minZ = new double[paddedSize];
        this.maxX = new double[paddedSize];
        this.maxY = new double[paddedSize];
        this.maxZ = new double[paddedSize];
        this.customBoxes = new boolean[entities.length];
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    public static boolean hasUsedNeon() {
        return used;
    }

    public static @Nullable CollisionBounds attach(Collection<?> section) {
        Entity[] entities = new Entity[section.size()];
        int size = 0;
        for (Object candidate : section) {
            if (!(candidate instanceof Entity entity) || !(entity instanceof Member member)
                    || member.lithium$getCollisionBounds() != null || size == entities.length) {
                return null;
            }
            entities[size++] = entity;
        }
        if (size != entities.length) {
            return null;
        }

        CollisionBounds bounds = new CollisionBounds(entities);
        for (int i = 0; i < size; i++) {
            Entity entity = entities[i];
            Member member = (Member) entity;
            if (member.lithium$getCollisionBounds() != null) {
                bounds.detach();
                return null;
            }
            bounds.update(i, entity.getBoundingBox());
            member.lithium$setCollisionBounds(bounds, i);
        }
        return bounds;
    }

    public void detach() {
        this.attached = false;
        this.revision++;
        for (Entity entity : this.entities) {
            Member member = (Member) entity;
            if (member.lithium$getCollisionBounds() == this) {
                member.lithium$setCollisionBounds(null, 0);
            }
        }
    }

    public void update(int index, AABB box) {
        // Subclasses can override intersects. Let those sections use the original virtual call.
        boolean custom = box == null || box.getClass() != AABB.class;
        if (custom != this.customBoxes[index]) {
            this.customBoxes[index] = custom;
            this.customBoxCount += custom ? 1 : -1;
        }
        if (!custom) {
            this.minX[index] = box.minX;
            this.minY[index] = box.minY;
            this.minZ[index] = box.minZ;
            this.maxX[index] = box.maxX;
            this.maxY[index] = box.maxY;
            this.maxZ[index] = box.maxZ;
        }
        this.revision++;
    }

    public int revision() {
        return this.revision;
    }

    public boolean isAttached() {
        return this.attached;
    }

    public boolean canUseNeon() {
        return this.attached && this.customBoxCount == 0;
    }

    public int size() {
        return this.entities.length;
    }

    public Entity entityAt(int index) {
        return this.entities[index];
    }

    /** Bit zero corresponds to the entity at start. */
    public long intersections(AABB query, int start, int count) {
        return Neon.intersections(this, query, start, count);
    }

    public boolean isSelective(AABB query) {
        // A scan can skip non-overlapping candidates in bulk. Prefer the scalar loop when almost every box overlaps.
        boolean selective = this.canUseNeon() && Long.bitCount(this.intersections(query, 0, DENSITY_SAMPLE)) <= 6;
        if (selective && !used) {
            used = true;
        }
        return selective;
    }

    public interface Member {
        @Nullable CollisionBounds lithium$getCollisionBounds();

        void lithium$setCollisionBounds(@Nullable CollisionBounds bounds, int index);
    }

    // Keep Vector API linkage out of the scalar path.
    private static final class Neon {
        private static long intersections(CollisionBounds cache, AABB query, int start, int count) {
            var species = DoubleVector.SPECIES_128;
            var queryMaxX = DoubleVector.broadcast(species, query.maxX);
            var queryMaxY = DoubleVector.broadcast(species, query.maxY);
            var queryMaxZ = DoubleVector.broadcast(species, query.maxZ);
            var queryMinX = DoubleVector.broadcast(species, query.minX);
            var queryMinY = DoubleVector.broadcast(species, query.minY);
            var queryMinZ = DoubleVector.broadcast(species, query.minZ);
            int end = Math.min(cache.entities.length, start + count);
            long hits = 0;

            for (int i = start; i < end; i += 2) {
                long pair = DoubleVector.fromArray(species, cache.minX, i).compare(VectorOperators.LT, queryMaxX)
                        .and(DoubleVector.fromArray(species, cache.maxX, i).compare(VectorOperators.GT, queryMinX))
                        .and(DoubleVector.fromArray(species, cache.minY, i).compare(VectorOperators.LT, queryMaxY))
                        .and(DoubleVector.fromArray(species, cache.maxY, i).compare(VectorOperators.GT, queryMinY))
                        .and(DoubleVector.fromArray(species, cache.minZ, i).compare(VectorOperators.LT, queryMaxZ))
                        .and(DoubleVector.fromArray(species, cache.maxZ, i).compare(VectorOperators.GT, queryMinZ))
                        .toLong();
                hits |= pair << (i - start);
            }
            int size = end - start;
            return size == MASK_ENTITIES ? hits : hits & ((1L << size) - 1);
        }
    }
}
