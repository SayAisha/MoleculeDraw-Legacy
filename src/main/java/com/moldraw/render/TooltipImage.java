package com.moldraw.render;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import com.moldraw.config.ConfigState;

public abstract class TooltipImage {

    public int id = -1;

    private List<String> lines;
    private int linesCap = -1, linesVersion = -1;

    public abstract int width();

    public abstract int height();

    public abstract void draw(int x, int y);

    public void fit(int maxWidth) {}

    // placeholder lines only change with the config or the screen width, so keep them between frames
    public List<String> cachedLines(int cap) {
        return cap == linesCap && linesVersion == ConfigState.version() ? lines : null;
    }

    public void cacheLines(int cap, List<String> lines) {
        this.lines = lines;
        linesCap = cap;
        linesVersion = ConfigState.version();
    }

    public static void drawTexts(int x, int y, List<Object[]> texts, boolean shadow) {
        render(x, y, null, 0, texts, shadow);
    }

    // texts are {String, x, y, argb}; px holds n (x, y, argb) triples drawn as single pixels
    protected static void render(int x, int y, int[] px, int n, List<Object[]> texts, boolean shadow) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        boolean hadLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean hadTexture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean hadBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        boolean building = false;
        try {
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            if (n > 0) {
                GlStateManager.disableTexture2D();
                buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                building = true;
                for (int i = 0; i < n; i++) {
                    int c = px[i * 3 + 2];
                    int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                    double X = x + px[i * 3], Y = y + px[i * 3 + 1];
                    buf.pos(X, Y + 1, 0).color(r, g, b, 255).endVertex();
                    buf.pos(X + 1, Y + 1, 0).color(r, g, b, 255).endVertex();
                    buf.pos(X + 1, Y, 0).color(r, g, b, 255).endVertex();
                    buf.pos(X, Y, 0).color(r, g, b, 255).endVertex();
                }
                building = false;
                tess.draw();
            }
            GlStateManager.enableTexture2D();
            for (Object[] t : texts) font.drawString((String) t[0], x + (int) t[1], y + (int) t[2], (int) t[3], shadow);
        } finally {
            if (building) buf.finishDrawing();
            GlStateManager.color(1f, 1f, 1f, 1f);
            GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA);
            if (!hadBlend) GlStateManager.disableBlend();
            if (hadLighting) GlStateManager.enableLighting();
            if (hadTexture) GlStateManager.enableTexture2D();
            else GlStateManager.disableTexture2D();
        }
    }
}
