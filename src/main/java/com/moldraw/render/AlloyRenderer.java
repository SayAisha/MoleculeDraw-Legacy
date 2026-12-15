package com.moldraw.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

import com.moldraw.AlloyData;
import com.moldraw.AlloyData.Part;
import com.moldraw.AlloyData.Seg;
import com.moldraw.config.ConfigState;
import com.moldraw.config.MolDrawConfig;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.stack.MaterialStack;

public final class AlloyRenderer extends TooltipImage {

    private final Material material;
    private int version = -1;
    private int w, h, dx, dy, n;
    private int[] px = new int[1024 * 3];
    private final List<Object[]> texts = new ArrayList<>();

    public AlloyRenderer(Material material) {
        this.material = material;
    }

    @Override
    public int width() {
        ensure();
        return w;
    }

    @Override
    public int height() {
        ensure();
        return h;
    }

    @Override
    public void draw(int x, int y) {
        ensure();
        render(x + dx, y + dy, px, n, texts, true);
    }

    private void ensure() {
        int v = ConfigState.version();
        if (v == version) return;
        version = v;
        build();
    }

    private void put(int x, int y, int c) {
        if (n * 3 + 3 > px.length) px = Arrays.copyOf(px, px.length * 2);
        px[n * 3] = x;
        px[n * 3 + 1] = y;
        px[n * 3 + 2] = c;
        n++;
    }

    private void line(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            put(x0, y0, 0xFFFFFFFF);
            int e2 = 2 * err;
            if (e2 >= dy) {
                if (x0 == x1) break;
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                if (y0 == y1) break;
                err += dx;
                y0 += sy;
            }
        }
    }

    private void build() {
        n = 0;
        texts.clear();
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int r = MolDrawConfig.alloy.pieChartRadius, lh = font.FONT_HEIGHT;
        List<Part> parts = AlloyData.components(material);
        long total = 0;
        for (Part p : parts) total += AlloyData.weight(p);
        int k = parts.size();
        if (total <= 0 || k == 0) {
            w = h = dx = dy = 0;
            return;
        }
        double[] start = new double[k], mid = new double[k];
        long cur = 0;
        for (int i = 0; i < k; i++) {
            long wgt = AlloyData.weight(parts.get(i));
            start[i] = Math.PI * 2 * cur / total;
            mid[i] = Math.PI * (2 * cur + wgt) / total;
            cur += wgt;
        }
        int minX = -r, maxX = r, minY = -r, maxY = r;
        List<int[]> lines = new ArrayList<>();
        int atMost = Integer.MAX_VALUE, atLeast = Integer.MIN_VALUE;
        for (int i = 0; i < k; i++) {
            Part p = parts.get(i);
            double pct = AlloyData.weight(p) * 100d / total;
            List<Seg> segs = new ArrayList<>();
            segs.add(new Seg((pct < 0.1 ? "<0.1%" : String.format(Locale.ROOT, "%.1f%%", pct)) + " ", 0xFFFFFFFF));
            AlloyData.formula(new MaterialStack(p.material, 1), true, segs);
            int tw = 0;
            for (Seg s : segs) tw += font.getStringWidth(s.text);
            int cx = (int) (Math.sin(mid[i]) * 0.9 * r), cy = (int) (-Math.cos(mid[i]) * 0.9 * r);
            boolean left = mid[i] > Math.PI;
            int ex = (left ? -1 : 1) * (r + 10), ty, tx;
            if (left) {
                ty = Math.min(cy - lh / 2, atMost);
                atMost = ty - lh - 1;
                tx = ex - 5 - tw;
            } else {
                ty = Math.max(cy - lh / 2, atLeast);
                atLeast = ty + lh + 1;
                tx = ex + 5;
            }
            lines.add(new int[] { cx, cy, ty + lh / 2, ex });
            int x = tx;
            for (Seg s : segs) {
                texts.add(new Object[] { s.text, x, ty, s.color });
                x += font.getStringWidth(s.text);
            }
            minX = Math.min(minX, tx);
            maxX = Math.max(maxX, tx + tw);
            minY = Math.min(minY, ty);
            maxY = Math.max(maxY, ty + lh);
        }
        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                if (x * x + y * y > r * r + r) continue;
                double a = Math.atan2(x, -y);
                if (a < 0) a += Math.PI * 2;
                int s = 0;
                while (s + 1 < k && a > start[s + 1]) s++;
                put(x, y, AlloyData.color(parts.get(s).material) | 0xFF000000);
            }
        }
        for (int[] l : lines) {
            line(l[0], l[1], l[0], l[2]);
            line(l[0], l[2], l[3], l[2]);
        }
        dx = 2 - minX;
        dy = 2 - minY;
        w = maxX - minX + 4;
        h = maxY - minY + 4;
    }
}
