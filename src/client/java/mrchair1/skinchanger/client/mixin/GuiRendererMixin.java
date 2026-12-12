package mrchair1.skinchanger.client.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Pools extra {@link GuiSkinRenderer} instances when more than one {@link GuiSkinRenderState}
 * is submitted in the same frame (e.g., the 3 Loadout preview cards), preventing subsequent
 * skins from overwriting the single vanilla renderer's GPU texture before blits execute.
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow
    @Final
    private GuiRenderState renderState;

    @Shadow
    @Final
    private FeatureRenderDispatcher featureRenderDispatcher;

    @Unique
    private final List<GuiSkinRenderer> skinchanger$extraSkinRenderers = new ArrayList<>();

    @Unique
    private int skinchanger$skinRenderCount = 0;

    @Inject(method = "preparePictureInPicture", at = @At("HEAD"))
    private void skinchanger$resetSkinRenderCount(CallbackInfo ci) {
        this.skinchanger$skinRenderCount = 0;
    }

    @Inject(method = "preparePictureInPictureState", at = @At("HEAD"), cancellable = true)
    private <T extends PictureInPictureRenderState> void skinchanger$poolExtraSkinRenderers(
            T pictureInPictureState,
            int guiScale,
            CallbackInfo ci
    ) {
        if (!(pictureInPictureState instanceof GuiSkinRenderState skinState)) {
            return;
        }

        int index = this.skinchanger$skinRenderCount++;
        if (index == 0) {
            return;
        }

        int extraIdx = index - 1;
        while (this.skinchanger$extraSkinRenderers.size() <= extraIdx) {
            this.skinchanger$extraSkinRenderers.add(new GuiSkinRenderer());
        }
        this.skinchanger$extraSkinRenderers.get(extraIdx).prepare(
                skinState,
                this.renderState,
                this.featureRenderDispatcher,
                guiScale
        );
        ci.cancel();
    }

    @Inject(method = "clearUnusedOversizedItemRenderers", at = @At("TAIL"))
    private void skinchanger$trimUnusedExtraSkinRenderers(CallbackInfo ci) {
        int neededExtras = Math.max(0, this.skinchanger$skinRenderCount - 1);
        while (this.skinchanger$extraSkinRenderers.size() > neededExtras) {
            GuiSkinRenderer unused = this.skinchanger$extraSkinRenderers.removeLast();
            unused.close();
        }
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void skinchanger$closeExtraSkinRenderers(CallbackInfo ci) {
        for (GuiSkinRenderer renderer : this.skinchanger$extraSkinRenderers) {
            renderer.close();
        }
        this.skinchanger$extraSkinRenderers.clear();
    }
}
