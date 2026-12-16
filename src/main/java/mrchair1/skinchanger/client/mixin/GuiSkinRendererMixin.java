package mrchair1.skinchanger.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import mrchair1.skinchanger.client.PlayerPreviewWidget;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.kikugie.fletching_table.annotation.MixinEnvironment;

@Mixin(GuiSkinRenderer.class)
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
public abstract class GuiSkinRendererMixin {

    @Inject(
            method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiSkinRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
            at = @At("TAIL")
    )
    private void onRenderToTexture(
            GuiSkinRenderState skinState,
            PoseStack modelStack,
            SubmitNodeCollector submitNodeCollector,
            CallbackInfo ci
    ) {
        if (skinState.playerModel() instanceof PlayerPreviewWidget.CapedPlayerModel capedModel) {
            Identifier capeTexture = capedModel.getCapeTexture();
            if (capeTexture != null) {
                //? if >=26.3 {
                /*submitNodeCollector.submitModel(
                        capedModel.getCapeModel(),
                        Unit.INSTANCE,
                        modelStack,
                        capeTexture,
                        15728880,
                        OverlayTexture.NO_OVERLAY,
                        0
                );
                *///?} else {
                submitNodeCollector.submitModel(
                        capedModel.getCapeModel(),
                        Unit.INSTANCE,
                        modelStack,
                        capeTexture,
                        15728880,
                        OverlayTexture.NO_OVERLAY,
                        0,
                        null
                );
                //?}
            }
        }
    }
}
