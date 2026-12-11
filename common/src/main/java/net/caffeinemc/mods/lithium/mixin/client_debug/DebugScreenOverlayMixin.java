package net.caffeinemc.mods.lithium.mixin.client_debug;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
    @Shadow @Final
    private Minecraft minecraft;

    @Unique private static final long LITHIUM_DEBUG_REFRESH_NANOS = 200_000_000L;
    @Unique private WeakReference<ClientLevel> lithium$cachedLevel;
    @Unique private long lithium$cachedEntriesVersion;
    @Unique private long lithium$lastRefresh;
    @Unique private boolean lithium$reuseText;
    @Unique private List<String> lithium$leftLines;
    @Unique private List<String> lithium$rightLines;

    @WrapOperation(
            method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;")
    )
    private Iterator<Identifier> lithium$refreshDebugEntries(Collection<Identifier> entries, Operation<Iterator<Identifier>> original) {
        long now = System.nanoTime();
        long version = this.minecraft.debugEntries.getCurrentlyEnabledVersion();
        boolean visible = this.minecraft.debugEntries.isOverlayVisible();
        this.lithium$reuseText = visible && this.lithium$leftLines != null && this.lithium$rightLines != null
                && this.lithium$cachedLevel.get() == this.minecraft.level && this.lithium$cachedEntriesVersion == version
                && now - this.lithium$lastRefresh < LITHIUM_DEBUG_REFRESH_NANOS;
        if (this.lithium$reuseText) {
            return Collections.emptyIterator();
        }

        this.lithium$leftLines = null;
        this.lithium$rightLines = null;
        if (visible) {
            this.lithium$cachedLevel = new WeakReference<>(this.minecraft.level);
            this.lithium$cachedEntriesVersion = version;
            this.lithium$lastRefresh = now;
        }
        return original.call(entries);
    }

    @WrapOperation(
            method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;extractLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;ZI)V")
    )
    private void lithium$drawDebugText(DebugScreenOverlay overlay, GuiGraphicsExtractor graphics, List<String> lines,
                                       boolean alignLeft, int width, Operation<Void> original) {
        if (this.lithium$reuseText) {
            lines = alignLeft ? this.lithium$leftLines : this.lithium$rightLines;
        } else if (this.minecraft.debugEntries.isOverlayVisible()) {
            if (alignLeft) {
                this.lithium$leftLines = lines;
            } else {
                this.lithium$rightLines = lines;
            }
        }

        original.call(overlay, graphics, lines, alignLeft, width);
    }
}
