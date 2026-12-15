package com.moldraw.render;

import java.awt.Color;

import com.moldraw.config.MolDrawConfig;
import com.moldraw.model.Element;

public final class MolColors {
    public static final int FALLBACK = 0xFFFFFF55; // yellow

    private static final int[] CHAT_COLORS = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
            0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };

    private MolColors() {}

    public static int defaultColor() {
        String str = MolDrawConfig.color.defaultColor;
        if (str == null) return FALLBACK;
        str = str.trim();
        if (str.length() == 2 && str.charAt(0) == '§') {
            int i = Character.digit(str.charAt(1), 16);
            return i < 0 ? FALLBACK : CHAT_COLORS[i] | 0xFF000000;
        }
        if (str.length() == 7 && str.charAt(0) == '#') {
            int rgb = 0;
            for (int k = 1; k < 7; k++) {
                int d = Character.digit(str.charAt(k), 16);
                if (d < 0) return FALLBACK;
                rgb = rgb << 4 | d;
            }
            return rgb | 0xFF000000;
        }
        return FALLBACK;
    }

    public static int lighten(int argb) {
        return brighten(argb, (float) MolDrawConfig.color.minimumBrightness);
    }

    public static int readable(int argb) {
        return brighten(argb, 0.6f);
    }

    private static int brighten(int argb, float min) {
        float[] hsb = new float[3];
        Color.RGBtoHSB(argb >> 16 & 255, argb >> 8 & 255, argb & 255, hsb);
        hsb[2] = Math.max(hsb[2], min);
        return Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
    }

    private static int rawColorForElement(Element element) {
        int def = defaultColor();
        switch (element.colorKind) {
            case ALWAYS:
                return element.color;
            case OPTIONAL:
                return MolDrawConfig.color.colors ? element.color : def;
            default:
                return def;
        }
    }

    public static int colorForElement(Element element) {
        return lighten(rawColorForElement(element));
    }
}
