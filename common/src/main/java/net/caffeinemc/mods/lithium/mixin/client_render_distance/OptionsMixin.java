package net.caffeinemc.mods.lithium.mixin.client_render_distance;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Options.class)
public abstract class OptionsMixin {
    @Unique
    private static final int lithium$maxRenderDistance =
            Integer.getInteger("lithium.maxRenderDistance", Integer.MAX_VALUE);

    @ModifyReturnValue(method = "getEffectiveRenderDistance", at = @At("RETURN"))
    private int lithium$capRenderDistance(int distance) {
        return lithium$maxRenderDistance >= 2 ? Math.min(distance, lithium$maxRenderDistance) : distance;
    }
}
