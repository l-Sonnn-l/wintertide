package dev.sonnn.wintertide.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int wintertide$getLeftPos();

    @Accessor("topPos")
    int wintertide$getTopPos();

    @Accessor("imageWidth")
    int wintertide$getImageWidth();

    @Accessor("imageHeight")
    int wintertide$getImageHeight();
}
