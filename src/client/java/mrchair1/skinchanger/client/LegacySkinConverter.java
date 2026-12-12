package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

public class LegacySkinConverter {

    public static void checkAndConvert(File file) {
        try {
            boolean needsConversion = false;
            int width = 0;

            // 1. Check if the image is 64x32
            try (InputStream in = new FileInputStream(file)) {
                NativeImage image = NativeImage.read(in);
                if (image.getHeight() == image.getWidth() / 2) {
                    needsConversion = true;
                    width = image.getWidth();
                }
                image.close();
            }

            // 2. If it is an old skin, upgrade it!
            if (needsConversion) {
                try (InputStream in = new FileInputStream(file)) {
                    NativeImage oldImg = NativeImage.read(in);

                    // Create a transparent 64x64 canvas
                    NativeImage newImg = new NativeImage(width, width, true);
                    int scale = width / 64;

                    // --- NEW: Copy ONLY the exact body parts to avoid black backgrounds ---
                    copyRect(oldImg, newImg, 0, 0, 0, 0, 32 * scale, 16 * scale, false); // Head
                    copyRect(oldImg, newImg, 0, 16 * scale, 0, 16 * scale, 16 * scale, 16 * scale, false); // Right Leg
                    copyRect(oldImg, newImg, 16 * scale, 16 * scale, 16 * scale, 16 * scale, 24 * scale, 16 * scale, false); // Body
                    copyRect(oldImg, newImg, 40 * scale, 16 * scale, 40 * scale, 16 * scale, 16 * scale, 16 * scale, false); // Right Arm

                    // --- NEW: Hat Layer Opacity Check ---
                    // If the hat layer is a solid block of color (no transparency), it's a legacy MS Paint background.
                    boolean hasTransparentPixels = false;
                    for (int x = 32 * scale; x < 64 * scale; x++) {
                        for (int y = 0; y < 16 * scale; y++) {
                            int pixelColor = oldImg.getPixel(x, y);
                            int alpha = (pixelColor >> 24) & 0xFF;
                            if (alpha < 255) {
                                hasTransparentPixels = true;
                                break;
                            }
                        }
                        if (hasTransparentPixels) break;
                    }

                    // Only copy the hat if it has transparency (meaning it's an actual hat)
                    if (hasTransparentPixels) {
                        copyRect(oldImg, newImg, 32 * scale, 0, 32 * scale, 0, 32 * scale, 16 * scale, false);
                    }

                    // --- Mirror the Limbs ---
                    // Mirror Right Leg (X:0, Y:16) to Left Leg (X:16, Y:48)
                    mirrorLimb(oldImg, newImg, 0, 16 * scale, 16 * scale, 48 * scale, scale);

                    // Mirror Right Arm (X:40, Y:16) to Left Arm (X:32, Y:48)
                    mirrorLimb(oldImg, newImg, 40 * scale, 16 * scale, 32 * scale, 48 * scale, scale);

                    // Overwrite the file with the new 64x64 transparent version
                    newImg.writeToFile(file.toPath());

                    newImg.close();
                    oldImg.close();
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to convert legacy skin: ".concat(file.getName()));
        }
    }

    private static void mirrorLimb(NativeImage oldImg, NativeImage newImg, int oldX, int oldY, int newX, int newY, int scale) {
        // Top and Bottom are simply flipped horizontally
        copyRect(oldImg, newImg, oldX + 4 * scale, oldY, newX + 4 * scale, newY, 4 * scale, 4 * scale, true);
        copyRect(oldImg, newImg, oldX + 8 * scale, oldY, newX + 8 * scale, newY, 4 * scale, 4 * scale, true);

        // Right side becomes Left side (and vice versa)
        copyRect(oldImg, newImg, oldX, oldY + 4 * scale, newX + 8 * scale, newY + 4 * scale, 4 * scale, 12 * scale, false);
        copyRect(oldImg, newImg, oldX + 8 * scale, oldY + 4 * scale, newX, newY + 4 * scale, 4 * scale, 12 * scale, false);

        // Front and Back are flipped horizontally
        copyRect(oldImg, newImg, oldX + 4 * scale, oldY + 4 * scale, newX + 4 * scale, newY + 4 * scale, 4 * scale, 12 * scale, true);
        copyRect(oldImg, newImg, oldX + 12 * scale, oldY + 4 * scale, newX + 12 * scale, newY + 4 * scale, 4 * scale, 12 * scale, true);
    }

    private static void copyRect(NativeImage oldImg, NativeImage newImg, int srcX, int srcY, int tgtX, int tgtY, int width, int height, boolean flipX) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int readX = flipX ? (width - 1 - x) : x;
                newImg.setPixel(tgtX + x, tgtY + y, oldImg.getPixel(srcX + readX, srcY + y));
            }
        }
    }
}
