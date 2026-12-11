package net.caffeinemc.mods.lithium.mixin.chunk.serialization;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.lithium.common.entity.pushable.CollisionBounds;
import net.caffeinemc.mods.lithium.common.world.chunk.ChunkPalettePacking;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(DebugScreenOverlay.class)
public class DebugScreenOverlayMixin {
    @ModifyExpressionValue(
            method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;isOverlayVisible()Z")
    )
    private boolean addChunkPackingStatus(boolean overlayVisible, @Local(ordinal = 0) List<String> leftLines) {
        if (overlayVisible) {
            String collisionStatus = "Normal (scalar)";
            if (CollisionBounds.hasUsedNeon()) {
                collisionStatus = "SIMD (NEON), used";
            } else if (CollisionBounds.isEnabled()) {
                collisionStatus = "SIMD (NEON), ready for dense sections";
            }
            leftLines.add(0, "Lithium entity collision filtering: " + collisionStatus);
            if (ChunkPalettePacking.hasUsedNeon()) {
                leftLines.add(0, "Lithium chunk packing: SIMD (NEON), used");
            } else if (ChunkPalettePacking.isNeonEnabled()) {
                leftLines.add(0, "Lithium chunk packing: SIMD (NEON), ready");
            } else {
                leftLines.add(0, "Lithium chunk packing: Normal (scalar)");
            }
        }
        return overlayVisible;
    }
}
