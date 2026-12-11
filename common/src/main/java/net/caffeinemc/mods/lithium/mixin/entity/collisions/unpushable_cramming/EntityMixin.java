package net.caffeinemc.mods.lithium.mixin.entity.collisions.unpushable_cramming;

import net.caffeinemc.mods.lithium.common.entity.pushable.CollisionBounds;
import net.caffeinemc.mods.lithium.common.entity.pushable.FeetBlockCachingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin implements FeetBlockCachingEntity, CollisionBounds.Member {
    @Shadow
    private @Nullable BlockState inBlockState;

    @Unique
    private @Nullable CollisionBounds lithium$collisionBounds;
    @Unique
    private int lithium$collisionBoundsIndex;

    @Override
    public @Nullable CollisionBounds lithium$getCollisionBounds() {
        return this.lithium$collisionBounds;
    }

    @Override
    public void lithium$setCollisionBounds(@Nullable CollisionBounds bounds, int index) {
        this.lithium$collisionBounds = bounds;
        this.lithium$collisionBoundsIndex = index;
    }

    @Inject(method = "setBoundingBox", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/Entity;bb:Lnet/minecraft/world/phys/AABB;", shift = At.Shift.AFTER))
    private void lithium$updateCollisionBounds(AABB box, CallbackInfo ci) {
        CollisionBounds bounds = this.lithium$collisionBounds;
        if (bounds != null) {
            bounds.update(this.lithium$collisionBoundsIndex, ((Entity) (Object) this).getBoundingBox());
        }
    }

    @Inject(
            method = "setPosRaw(DDD)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/SectionPos;blockToSectionCoord(I)I",
                    ordinal = 0,
                    shift = At.Shift.BEFORE
            )
    )
    private void onPositionChanged(double x, double y, double z, CallbackInfo ci) {
        this.lithium$OnFeetBlockCacheDeleted();
    }

    @Inject(
            method = "baseTick()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z",
                    ordinal = 0,
                    shift = At.Shift.BEFORE
            )
    )
    private void onBaseTick(CallbackInfo ci) {
        this.lithium$OnFeetBlockCacheDeleted();
    }

    @Inject(
            method = "getInBlockState",
            at = @At(
                    value = "INVOKE_ASSIGN",
                    target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
                    shift = At.Shift.AFTER
            )
    )
    private void onBlockCached(CallbackInfoReturnable<BlockState> cir) {
        this.lithium$OnFeetBlockCacheSet(this.inBlockState);
    }

    @Override
    public BlockState lithium$getCachedFeetBlockState() {
        return this.inBlockState;
    }
}
