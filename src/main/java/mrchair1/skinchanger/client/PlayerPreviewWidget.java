package mrchair1.skinchanger.client;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/**
 * 3D player preview widget mirroring vanilla {@code PlayerSkinWidget} while also
 * supporting live cape rendering in the same depth-buffered GUI pass via {@code GuiSkinRendererMixin}.
 */
public class PlayerPreviewWidget extends AbstractWidget {
    private static final float MODEL_HEIGHT = 2.125F;
    private static final float FIT_SCALE = 0.97F;
    private static final float ROTATION_SENSITIVITY = 2.5F;
    private static final float DEFAULT_ROTATION_X = -5.0F;
    private static final float DEFAULT_ROTATION_Y = 30.0F;
    public static final float ROTATION_X_LIMIT = 50.0F;

    private final CapedPlayerModel wideModel;
    private final CapedPlayerModel slimModel;
    private final Supplier<PlayerSkin> skin;
    private float rotationX = DEFAULT_ROTATION_X;
    private float rotationY = DEFAULT_ROTATION_Y;
    private boolean clipToBounds = false;

    public PlayerPreviewWidget(int width, int height, EntityModelSet models, Supplier<PlayerSkin> skin) {
        super(0, 0, width, height, CommonComponents.EMPTY);

        ModelPart capeRoot = models.bakeLayer(ModelLayers.PLAYER_CAPE);
        // Apply the vanilla standing cape drape angle (6 degrees back) from PlayerCapeModel.setupAnim
        capeRoot.getChild("body").getChild("cape").rotateBy(
                new Quaternionf()
                        .rotateY((float) -Math.PI)
                        .rotateX(6.0F * (float) (Math.PI / 180.0))
                        .rotateY((float) Math.PI)
        );
        Model.Simple capeModel = new Model.Simple(capeRoot, RenderTypes::entitySolid);

        this.wideModel = new CapedPlayerModel(models.bakeLayer(ModelLayers.PLAYER), capeModel);
        this.slimModel = new CapedPlayerModel(models.bakeLayer(ModelLayers.PLAYER_SLIM), capeModel);
        this.skin = skin;
    }

    public float getRotationX() {
        return this.rotationX;
    }

    public float getRotationY() {
        return this.rotationY;
    }

    public void setRotation(float rotX, float rotY) {
        this.rotationX = rotX;
        this.rotationY = rotY;
    }

    public void setClipToBounds(boolean clipToBounds) {
        this.clipToBounds = clipToBounds;
    }

    public void setPreviewVisible(boolean visible) {
        //? if >=26.4 {
        /*this.setVisible(visible);
        *///?} else {
        this.visible = visible;
        //?}
    }

    @Override
    //? if >=26.4 {
    /*protected void extractWidgetRenderState(@NonNull GuiGraphicsExtractor graphics) {
    *///?} else {
    protected void extractWidgetRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    //?}
        float scale = FIT_SCALE * this.getHeight() / MODEL_HEIGHT;
        float pivotY = -1.0625F;
        PlayerSkin resolvedSkin = this.skin.get();
        CapedPlayerModel model = resolvedSkin.model() == PlayerModelType.SLIM ? this.slimModel : this.wideModel;
        model.setCapeTexture(resolvedSkin.cape() != null ? resolvedSkin.cape().texturePath() : null);

        if (this.clipToBounds) {
            graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
        }
        graphics.skin(
                model,
                resolvedSkin.body().texturePath(),
                scale,
                this.rotationX,
                this.rotationY,
                pivotY,
                this.getX(),
                this.getY(),
                this.getRight(),
                this.getBottom()
        );
        if (this.clipToBounds) {
            graphics.disableScissor();
        }
    }

    @Override
    protected void onDrag(@NonNull MouseButtonEvent event, double dx, double dy) {
        this.rotationX = Math.clamp(this.rotationX - (float) dy * ROTATION_SENSITIVITY, -ROTATION_X_LIMIT, ROTATION_X_LIMIT);
        this.rotationY += (float) dx * ROTATION_SENSITIVITY;
    }

    @Override
    public void playDownSound(@NonNull SoundManager soundManager) {
    }

    @Override
    protected void updateWidgetNarration(@NonNull NarrationElementOutput output) {
    }

    @Override
    public @Nullable ComponentPath nextFocusPath(@NonNull FocusNavigationEvent navigationEvent) {
        return null;
    }

    /**
     * {@link Model.Simple} carrying an optional cape model + texture to be rendered
     * in the same {@code GuiSkinRenderer} pass as the player body.
     */
    public static final class CapedPlayerModel extends Model.Simple {
        private final Model.Simple capeModel;
        private @Nullable Identifier capeTexture;

        public CapedPlayerModel(ModelPart bodyRoot, Model.Simple capeModel) {
            super(bodyRoot, RenderTypes::entityTranslucent);
            this.capeModel = capeModel;
        }

        public Model.Simple getCapeModel() {
            return this.capeModel;
        }

        public @Nullable Identifier getCapeTexture() {
            return this.capeTexture;
        }

        public void setCapeTexture(@Nullable Identifier capeTexture) {
            this.capeTexture = capeTexture;
        }
    }
}
