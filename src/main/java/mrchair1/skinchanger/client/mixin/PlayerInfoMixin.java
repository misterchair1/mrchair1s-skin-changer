package mrchair1.skinchanger.client.mixin;

import com.mojang.authlib.GameProfile;
import mrchair1.skinchanger.client.CapeManager;
import mrchair1.skinchanger.client.SkinManager;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.kikugie.fletching_table.annotation.MixinEnvironment;

import java.util.UUID;

@Mixin(PlayerInfo.class)
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
public abstract class PlayerInfoMixin {

    @Shadow
    public abstract GameProfile getProfile();

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void onGetSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerSkin original = cir.getReturnValue();
        if (original == null) {
            return;
        }

        GameProfile profile = this.getProfile();
        if (profile == null || profile.id() == null) {
            return;
        }

        UUID playerUuid = profile.id();
        if (SkinManager.shouldBypassOverridesForPlayer(playerUuid)) {
            return;
        }

        Identifier customSkinLocation = SkinManager.getSkinLocation(playerUuid);
        boolean hideCape = CapeManager.isCapeHidden(playerUuid);
        Identifier customCapeLocation = hideCape ? null : CapeManager.getCapeLocation(playerUuid);

        if (customSkinLocation == null && customCapeLocation == null && !hideCape) {
            return;
        }

        ClientAsset.Texture body = customSkinLocation != null
                ? new ClientAsset.ResourceTexture(customSkinLocation, customSkinLocation)
                : original.body();
        PlayerModelType model = customSkinLocation != null
                ? (SkinManager.isSlim(playerUuid) ? PlayerModelType.SLIM : PlayerModelType.WIDE)
                : original.model();

        // Matching vanilla PlayerSkin behavior: a cape texture backs both the cape layer and elytra;
        // null hides both cape and elytra textures cleanly.
        ClientAsset.Texture cape;
        ClientAsset.Texture elytra;
        if (hideCape) {
            cape = null;
            elytra = null;
        } else if (customCapeLocation != null) {
            cape = new ClientAsset.ResourceTexture(customCapeLocation, customCapeLocation);
            elytra = cape;
        } else {
            cape = original.cape();
            elytra = original.elytra();
        }

        cir.setReturnValue(new PlayerSkin(body, cape, elytra, model, original.secure()));
    }
}
