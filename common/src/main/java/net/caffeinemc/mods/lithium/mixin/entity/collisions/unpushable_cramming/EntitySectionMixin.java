package net.caffeinemc.mods.lithium.mixin.entity.collisions.unpushable_cramming;

import net.caffeinemc.mods.lithium.common.entity.pushable.CollisionBounds;
import net.caffeinemc.mods.lithium.common.entity.pushable.EntityPushablePredicate;
import net.caffeinemc.mods.lithium.common.entity.pushable.FeetBlockCachingEntity;
import net.caffeinemc.mods.lithium.common.entity.pushable.PushableEntityClassGroup;
import net.caffeinemc.mods.lithium.common.util.collections.ReferenceMaskedList;
import net.caffeinemc.mods.lithium.common.world.ClimbingMobCachingSection;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.util.Continuation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.Iterator;

@Mixin(EntitySection.class)
public abstract class EntitySectionMixin<T extends EntityAccess> implements ClimbingMobCachingSection {
    @Shadow
    @Final
    private ClassInstanceMultiMap<T> storage;
    @Shadow
    private Visibility chunkStatus;

    /**
     * Contains entities that are pushable under some conditions. Entities that are cached to be inside a climbable block
     * and therefore cannot be pushed (only applied to some entity types) are hidden by the mask until the cache is cleared.
     */
    @Unique
    private ReferenceMaskedList<Entity> pushableEntities;
    @Unique
    private CollisionBounds lithium$collisionBounds;
    @Unique
    private boolean lithium$queriedSinceMembershipChange;

    @Override
    public Continuation lithium$collectPushableEntities(Level world, Entity except, AABB box, EntityPushablePredicate<? super Entity> entityPushablePredicate, ArrayList<Entity> entities) {
        CollisionBounds bounds = this.lithium$getCollisionBounds();
        int overlapping = 0;
        int firstAdded = entities.size();
        if (bounds != null && bounds.isSelective(box)) {
            overlapping = lithium$collectWithNeon(bounds, except, box, entityPushablePredicate, entities);
        } else {
            Iterator<?> iterator = this.pushableEntities != null ? this.pushableEntities.iterator() : this.storage.iterator();
            while (iterator.hasNext()) {
                Entity entity = (Entity) iterator.next();
                if (entity.getBoundingBox().intersects(box) && lithium$isPushCandidate(entity, except)) {
                    overlapping++;
                    // This predicate may update the cached pushability of future candidates.
                    if (entityPushablePredicate.test(entity)) {
                        entities.add(entity);
                    }
                }
            }
        }
        if (this.pushableEntities == null && overlapping >= 25 && overlapping >= 2 * (entities.size() - firstAdded)) {
            this.startFilteringPushableEntities();
        }
        return Continuation.CONTINUE;
    }

    @Unique
    private CollisionBounds lithium$getCollisionBounds() {
        if (!CollisionBounds.isEnabled() || this.pushableEntities != null || this.storage.size() < CollisionBounds.MIN_ENTITIES) {
            return null;
        }
        if (this.lithium$collisionBounds == null) {
            if (!this.lithium$queriedSinceMembershipChange) {
                this.lithium$queriedSinceMembershipChange = true;
                return null;
            }
            this.lithium$collisionBounds = CollisionBounds.attach(this.storage);
        }
        return this.lithium$collisionBounds;
    }

    @Unique
    private int lithium$collectWithNeon(CollisionBounds bounds, Entity except, AABB box,
                                      EntityPushablePredicate<? super Entity> predicate, ArrayList<Entity> entities) {
        int overlapping = 0;
        int index = 0;
        while (true) {
            if (!bounds.isAttached()) {
                // Match the backing ArrayList iterator's behavior after a callback changes section membership.
                if (index == this.storage.size()) {
                    break;
                }
                throw new ConcurrentModificationException();
            }
            if (index >= bounds.size()) {
                break;
            }

            int batchStart = index;
            int nextBatch = batchStart + CollisionBounds.MASK_ENTITIES;
            int revision = bounds.revision();
            long mask;
            if (bounds.canUseNeon()) {
                mask = bounds.intersections(box, batchStart, CollisionBounds.MASK_ENTITIES);
            } else {
                // A callback may have installed a subclass with its own intersection method.
                mask = bounds.entityAt(batchStart).getBoundingBox().intersects(box) ? 1L : 0L;
                nextBatch = batchStart + 1;
            }

            while (mask != 0) {
                int candidateIndex = batchStart + Long.numberOfTrailingZeros(mask);
                Entity candidate = bounds.entityAt(candidateIndex);
                if (lithium$isPushCandidate(candidate, except)) {
                    overlapping++;
                    if (predicate.test(candidate)) {
                        entities.add(candidate);
                    }
                }
                if (revision != bounds.revision()) {
                    nextBatch = candidateIndex + 1;
                    break;
                }
                mask &= mask - 1;
            }

            index = nextBatch;
        }
        return overlapping;
    }

    @Unique
    private static boolean lithium$isPushCandidate(Entity entity, Entity except) {
        return !entity.isSpectator() && entity != except && !(entity instanceof EnderDragon);
    }

    @Unique
    private void lithium$invalidateCollisionBounds() {
        this.lithium$queriedSinceMembershipChange = false;
        if (this.lithium$collisionBounds != null) {
            this.lithium$collisionBounds.detach();
            this.lithium$collisionBounds = null;
        }
    }

    @Unique
    private void startFilteringPushableEntities() {
        this.lithium$invalidateCollisionBounds();
        this.pushableEntities = new ReferenceMaskedList<>();
        for (T entity : this.storage) {
            this.onStartClimbingCachingEntity((Entity) entity);
        }
    }

    @Unique
    private void stopFilteringPushableEntities() {
        this.pushableEntities = null;
    }

    //This might be called while the world is in an inconsistent state. E.g. the entity may be in a different section than
    //it is registered to.
    @Override
    public void lithium$onEntityModifiedCachedBlock(FeetBlockCachingEntity entity, BlockState newBlockState) {
        if (this.pushableEntities == null) {
            entity.lithium$SetClimbingMobCachingSectionUpdateBehavior(false);
        } else {
            this.updatePushabilityOnCachedStateChange(entity, newBlockState);
        }
    }

    @Unique
    private void updatePushabilityOnCachedStateChange(FeetBlockCachingEntity entity, BlockState newBlockState) {
        boolean visible = entityPushableHeuristic(newBlockState);
        //The entity might be moving into this section right now but isn't registered yet.
        // If the entity is not in the collection, do nothing.
        // When it becomes registered to this section, it will be set to the correct visibility as well.
        this.pushableEntities.setVisible((Entity) entity, visible);
    }

    @Unique
    private void onStartClimbingCachingEntity(Entity entity) {
        if (PushableEntityClassGroup.MAYBE_PUSHABLE.contains(entity)) {
            this.pushableEntities.add(entity);
            boolean shouldTrackBlockChanges = PushableEntityClassGroup.CACHABLE_UNPUSHABILITY.contains(entity);
            if (shouldTrackBlockChanges) {
                FeetBlockCachingEntity feetBlockCachingEntity = (FeetBlockCachingEntity) entity;
                this.updatePushabilityOnCachedStateChange(feetBlockCachingEntity, feetBlockCachingEntity.lithium$getCachedFeetBlockState());
                feetBlockCachingEntity.lithium$SetClimbingMobCachingSectionUpdateBehavior(true);
            }
        }
    }


    @Inject(method = "add(Lnet/minecraft/world/level/entity/EntityAccess;)V", at = @At("RETURN"))
    private void onEntityAdded(T entityLike, CallbackInfo ci) {
        this.lithium$invalidateCollisionBounds();
        if (this.pushableEntities != null) {
            if (!this.chunkStatus.isAccessible()) {
                this.stopFilteringPushableEntities();
            } else {
                this.onStartClimbingCachingEntity((Entity) entityLike);
                if (this.pushableEntities.totalSize() > this.storage.size()) {
                    //Todo: Decide on proper issue handling, printing a warning (?)
                    //something is leaking somewhere, maybe due to mod compat issues!
                    this.stopFilteringPushableEntities();
                }
            }
        }
    }

    @Inject(method = "remove(Lnet/minecraft/world/level/entity/EntityAccess;)Z", at = @At("RETURN"))
    private void onEntityRemoved(T entityLike, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            this.lithium$invalidateCollisionBounds();
        }
        if (this.pushableEntities != null) {
            if (!this.chunkStatus.isAccessible()) {
                this.stopFilteringPushableEntities();
            } else {
                this.pushableEntities.remove((Entity) entityLike);
            }
        }
    }

    /**
     * Whether entities with the given feet BlockState should be considered to be pushable. Some entity types are not
     * pushable when they are inside climbable blocks like ladders. Returns true for edge-cases
     * like entity in a trapdoor (which maybe is climbable due to a ladder below).
     *
     * @param cachedFeetBlockState cached BlockState at entity feet
     * @return whether the entity should be treated as pushable
     */
    @Unique
    private static boolean entityPushableHeuristic(BlockState cachedFeetBlockState) {
        return cachedFeetBlockState == null || !cachedFeetBlockState.is(BlockTags.CLIMBABLE);
    }
}
