package mrchair1.skinchanger.client;

import net.minecraft.world.entity.player.PlayerModelType;

public record PlayerSkinInfo(String name, PlayerModelType model, String error) {}