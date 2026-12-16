package com.archos.mediacenter.video.utils;

import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.palette.graphics.Palette;

/**
 * BackdropColorExtractor extracts dominant backdrop color and generates
 * rich ambient tint colors suitable for light or dark glass backdrops.
 */
public final class BackdropColorExtractor {

    private BackdropColorExtractor() {}

    /**
     * Extracts a rich, cinematic ambient background color from the bitmap artwork.
     * When isDarkTheme: deep, rich, moody ambient canvas with vivid hue.
     * When Light theme (!isDarkTheme): bright colors group (sky blue, bright cream, mint, etc.)
     * as luminous pastel ambient canvas.
     */
    @ColorInt
    public static int extractDominantColor(@Nullable Bitmap bitmap, boolean isDarkTheme) {
        if (bitmap == null || bitmap.isRecycled()) {
            return isDarkTheme ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9");
        }

        try {
            Palette palette = Palette.from(bitmap).generate();
            Palette.Swatch swatch;
            if (isDarkTheme) {
                // Dark theme: prefer deep rich swatches
                swatch = palette.getDarkVibrantSwatch();
                if (swatch == null) swatch = palette.getVibrantSwatch();
                if (swatch == null) swatch = palette.getDominantSwatch();
                if (swatch == null) swatch = palette.getDarkMutedSwatch();
                if (swatch == null) swatch = palette.getMutedSwatch();
            } else {
                // Light theme: select from bright colors group (e.g. bright sky blue in One Piece)
                swatch = palette.getLightVibrantSwatch();
                if (swatch == null) swatch = palette.getVibrantSwatch();
                if (swatch == null) swatch = palette.getLightMutedSwatch();
                if (swatch == null) swatch = palette.getDominantSwatch();
                if (swatch == null) swatch = palette.getMutedSwatch();
            }

            int targetColor = (swatch != null) ? swatch.getRgb() : 0;

            if (targetColor == 0) {
                // Fallback to sampling if palette returns nothing
                int width = bitmap.getWidth();
                int height = bitmap.getHeight();
                int sampleStepX = Math.max(1, width / 20);
                int sampleStepY = Math.max(1, height / 20);

                long totalRed = 0;
                long totalGreen = 0;
                long totalBlue = 0;
                int count = 0;

                for (int y = 0; y < height; y += sampleStepY) {
                    for (int x = 0; x < width; x += sampleStepX) {
                        int pixel = bitmap.getPixel(x, y);
                        totalRed += Color.red(pixel);
                        totalGreen += Color.green(pixel);
                        totalBlue += Color.blue(pixel);
                        count++;
                    }
                }

                if (count > 0) {
                    targetColor = Color.rgb((int) (totalRed / count), (int) (totalGreen / count), (int) (totalBlue / count));
                }
            }

            if (targetColor == 0) {
                return isDarkTheme ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9");
            }

            float[] hsv = new float[3];
            Color.colorToHSV(targetColor, hsv);

            if (isDarkTheme) {
                // Preserve the movie's distinctive hue with rich, noticeable saturation
                // while keeping the brightness at an elegant, deep cinematic 15%
                // so white text and badges remain crisp, but the ambient movie color is clearly felt!
                hsv[1] = Math.max(0.45f, Math.min(0.80f, hsv[1])); // rich saturation (not washed out)
                hsv[2] = 0.15f; // deep 15% dark luminance for high contrast text & rich color presence
                return Color.HSVToColor(hsv);
            } else {
                // Light theme: "bright colors group" - crisp, luminous pastel tint (e.g. bright sky blue for One Piece)
                // Distinct, fresh, clean ambient canvas with movie's bright group hue
                hsv[1] = Math.max(0.18f, Math.min(0.32f, hsv[1])); // 18-32% saturation gives noticeable clean color
                hsv[2] = 0.95f; // 95% brightness for elegant light canvas
                return Color.HSVToColor(hsv);
            }
        } catch (Exception e) {
            return isDarkTheme ? Color.parseColor("#0B0C10") : Color.parseColor("#F4F6F9");
        }
    }
}
