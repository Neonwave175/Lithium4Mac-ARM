package net.caffeinemc.mods.lithium.fabric.gametest;

import net.caffeinemc.mods.lithium.common.entity.pushable.CollisionBounds;
import net.caffeinemc.mods.lithium.common.entity.pushable.EntityPushablePredicate;
import net.caffeinemc.mods.lithium.common.world.ClimbingMobCachingSection;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

public class DenseEntityCollisionTest {
    @GameTest
    public void movingFutureCandidatesKeepsCollisionOrder(GameTestHelper context) {
        var section = new EntitySection<>(Entity.class, Visibility.TICKING);
        var members = new ArrayList<Entity>();
        var inside = new AABB(0, 0, 0, 1, 1, 1);
        var touching = new AABB(1, 0, 0, 2, 1, 1);
        for (int i = 0; i < 129; i++) {
            var entity = new ArmorStand(EntityTypes.ARMOR_STAND, context.getLevel());
            entity.setBoundingBox(i == 0 || i == 63 || i == 128 ? inside : touching);
            section.add(entity);
            members.add(entity);
        }
        ClimbingMobCachingSection collector = (ClimbingMobCachingSection) section;
        var hits = new ArrayList<Entity>();
        var seen = new ArrayList<Entity>();
        var predicate = new EntityPushablePredicate<Entity>() {
            @Override
            public boolean test(Entity entity) {
                seen.add(entity);
                if (entity == members.getFirst()) {
                    // Invalidate a pending hit and add a hit from the same vector batch.
                    members.get(1).setBoundingBox(inside);
                    members.get(63).setBoundingBox(touching);
                }
                return entity != members.get(1);
            }
        };
        collector.lithium$collectPushableEntities(context.getLevel(), null, inside, predicate, hits);
        members.get(1).setBoundingBox(touching);
        members.get(63).setBoundingBox(inside);
        seen.clear();
        hits.clear();

        collector.lithium$collectPushableEntities(context.getLevel(), null, inside, predicate, hits);
        context.assertTrue(seen.equals(List.of(members.getFirst(), members.get(1), members.getLast())), "Candidates ran out of order");
        context.assertTrue(hits.equals(List.of(members.getFirst(), members.getLast())), "Ordered filtered result differs");
        var tracked = (CollisionBounds.Member) members.getFirst();
        if (CollisionBounds.isEnabled()) {
            context.assertTrue(tracked.lithium$getCollisionBounds() != null && CollisionBounds.hasUsedNeon(),
                    "Dense filter did not use SIMD");
        }

        section.remove(members.getLast());
        context.assertTrue(tracked.lithium$getCollisionBounds() == null, "Section cache survived an entity removal");
        hits.clear();
        collector.lithium$collectPushableEntities(context.getLevel(), null, inside, predicate, hits);
        context.assertTrue(hits.equals(List.of(members.getFirst())), "Section membership change left a stale collision");
        context.succeed();
    }
}
