package com.moldraw.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

import com.moldraw.config.ConfigState;
import com.moldraw.config.MolDrawConfig;
import com.moldraw.model.Element;
import com.moldraw.model.Molecule;
import com.moldraw.model.Molecule.Atom;
import com.moldraw.model.Molecule.Bond;
import com.moldraw.model.Molecule.Circle;
import com.moldraw.model.Molecule.Line;
import com.moldraw.model.Molecule.Parens;
import com.moldraw.model.Molecule.Ring;

public final class MoleculeRenderer extends TooltipImage {
    private static final int LH = 9;
    private static final int DEBUG = 0xFFFF5555;

    private final Molecule mol;
    private int version = -1;
    private int maxW = Integer.MAX_VALUE;
    private int w, h, dx, dy;
    private int[] px = new int[256 * 3];
    private int n;
    private final List<Object[]> texts = new ArrayList<>();

    private interface Pixel {
        boolean ok(int x, int y, int count);
    }

    public MoleculeRenderer(Molecule mol) {
        this.mol = mol;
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
    public void fit(int maxWidth) {
        if (maxWidth == maxW) return;
        maxW = maxWidth;
        version = -1;
    }

    private void ensure() {
        int v = ConfigState.version();
        if (v == version) return;
        n = 0;
        dx = dy = 0;
        texts.clear();
        build();
        version = v;
    }

    private void put(int x, int y, int color) {
        if (n * 3 + 3 > px.length) px = Arrays.copyOf(px, px.length * 2);
        px[n * 3] = x;
        px[n * 3 + 1] = y;
        px[n * 3 + 2] = color;
        n++;
    }

    private void line(int x0, int y0, int x1, int y1, Pixel ok, IntBinaryOperator color) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx + dy, count = 0;
        while (true) {
            if (ok.ok(x0, y0, count++)) put(x0, y0, color.applyAsInt(x0, y0));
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

    private static int width(FontRenderer f, Element.Label l) {
        return l.element.invisible ? 0 : f.getStringWidth(l.toString());
    }

    private void build() {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int scale = MolDrawConfig.molecule.moleculeScale;
        boolean circleMode = MolDrawConfig.molecule.benzeneCircle == MolDrawConfig.AromaticMode.CIRCLE;
        int def = MolColors.defaultColor();

        Map<Integer, Atom> atoms = new LinkedHashMap<>();
        Map<Object, Ring> owner = new IdentityHashMap<>();
        List<Object> items = new ArrayList<>();
        for (Object o : mol.contents) {
            if (o instanceof Atom) atoms.putIfAbsent(((Atom) o).index, (Atom) o);
            if (!(o instanceof Ring)) {
                items.add(o);
                continue;
            }
            Ring r = (Ring) o;
            float[][] pts = ringPoints(r);
            for (int i = 0; i < pts.length; i++) {
                Atom a = new Atom();
                a.index = r.indices[i];
                a.x = pts[i][0];
                a.y = pts[i][1];
                atoms.putIfAbsent(a.index, a);
                items.add(a);
                Bond b = new Bond();
                b.a = a.index;
                b.b = r.indices[(i + 1) % pts.length];
                b.lines = !circleMode && i % 2 == 1 ? new Line[] { Line.SOLID, Line.SOLID } : new Line[] { Line.SOLID };
                items.add(b);
                owner.put(b, r);
            }
            if (circleMode) {
                Circle c = new Circle();
                c.m00 = c.m11 = (float) Math.hypot(r.nextX - r.firstX, r.nextY - r.firstY) * 2 / 3;
                c.atoms = r.indices;
                items.add(c);
                owner.put(c, r);
            }
        }
        if (atoms.isEmpty()) {
            w = h = 0;
            return;
        }

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Atom a : atoms.values()) {
            minX = Math.min(minX, a.x);
            maxX = Math.max(maxX, a.x);
            minY = Math.min(minY, a.y);
            maxY = Math.max(maxY, a.y);
        }
        boolean top = false, topTop = false, botBot = false, lefLef = false, parenLef = false;
        for (Atom a : atoms.values()) {
            boolean vis = !a.isInvisible();
            if (Math.abs(maxY - a.y) < 0.1 && vis) {
                top = true;
                topTop |= a.above != null;
            }
            botBot |= Math.abs(minY - a.y) < 0.1 && vis && a.below != null;
            if (Math.abs(minX - a.x) < 0.1) {
                lefLef |= vis && a.left != null;
                for (Object o : items) {
                    if (o instanceof Parens) for (int i : ((Parens) o).atoms) parenLef |= i == a.index;
                }
            }
        }
        int pad = 32 + (lefLef ? 12 : 0) + (parenLef ? 6 : 0);
        while (scale > 4 && (int) Math.ceil((maxX - minX) * scale) + pad > maxW) scale--;
        int sizeX = (int) Math.ceil((maxX - minX) * scale), sizeY = (int) Math.ceil((maxY - minY) * scale);
        w = sizeX + pad;
        h = sizeY + 20 + (botBot ? 10 : 0) + (topTop ? 10 : 0);

        float offX = 8 + (lefLef ? 12 : 0) + (parenLef ? 6 : 0);
        float offY = topTop ? LH * 3 / 2f : top ? LH / 2f : 3;
        final float fMinX = minX, fMaxY = maxY;
        final int fs = scale;
        final float[] sc = new float[2];
        BiConsumer<Float, Float> toScaled = (x, y) -> {
            sc[0] = (x - fMinX) * fs + offX;
            sc[1] = -((y - fMaxY) * fs) + offY;
        };

        Map<Atom, int[]> pos = new HashMap<>();
        for (Atom a : atoms.values()) {
            toScaled.accept(a.x, a.y);
            pos.put(a, new int[] { (int) sc[0], (int) sc[1] });
        }

        for (Object o : items) {
            if (!(o instanceof Atom)) continue;
            Atom a = (Atom) o;
            int[] p = pos.get(a);
            if (p == null) continue; // ring atom whose index was already taken by an explicit atom
            int cw = font.getStringWidth(a.main.toString());
            text(a.main, p[0] + (int) Math.floor(-cw / 2f) + 1, p[1] + 1);
            text(a.right, p[0] + (int) Math.floor(cw / 2f) + 1, p[1] + 1);
            if (a.left != null) text(a.left, p[0] - font.getStringWidth(a.left.toString()) + (int) Math.floor(-cw / 2f), p[1] + 1);
            if (a.above != null) text(a.above, p[0] + (int) Math.floor(-font.getStringWidth(a.above.toString()) / 2f) + 1, p[1] - LH + 1);
            if (a.below != null) text(a.below, p[0] + (int) Math.floor(-font.getStringWidth(a.below.toString()) / 2f) + 1, p[1] + LH + 1);
            if (MolDrawConfig.debug.debugMode) texts.add(new Object[] { Integer.toString(a.index), p[0] - 5, p[1] - 2, DEBUG });
        }

        for (Object o : items) {
            if (o instanceof Parens) parens((Parens) o, atoms, font, def, scale, toScaled, sc);
        }
        Map<Ring, IntBinaryOperator> flags = new IdentityHashMap<>();
        if (MolDrawConfig.fun.aromanticBenzene) {
            for (Ring r : new LinkedHashSet<>(owner.values())) {
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                for (int i : r.indices) {
                    int y = pos.get(atoms.get(i))[1];
                    lo = Math.min(lo, y - 1);
                    hi = Math.max(hi, y + LH + 1);
                }
                final int top0 = lo;
                final float span = hi - lo;
                flags.put(r, (px, py) -> {
                    float yo = (py - top0) / span;
                    return MolColors.lighten(yo < 0.2f ? 0xff3aa740 : yo < 0.4f ? 0xffa8d47a : yo < 0.6f ? 0xffffffff
                            : yo < 0.8f ? 0xffaaabaa : 0xff000000);
                });
            }
        }
        for (Object o : items) {
            IntBinaryOperator ov = flags.get(owner.get(o));
            if (o instanceof Bond) bond((Bond) o, atoms, pos, font, ov);
            else if (o instanceof Circle) circle((Circle) o, atoms, def, toScaled, sc, ov);
        }
        int lo = 0, hi = 0, left = 0, right = w;
        for (int i = 0; i < n; i++) {
            lo = Math.min(lo, px[i * 3 + 1]);
            hi = Math.max(hi, px[i * 3 + 1] + 1);
            left = Math.min(left, px[i * 3]);
            right = Math.max(right, px[i * 3] + 1);
        }
        for (Object[] t : texts) {
            String str = (String) t[0];
            if (str.isEmpty()) continue;
            lo = Math.min(lo, (int) t[2]);
            hi = Math.max(hi, (int) t[2] + LH);
            left = Math.min(left, (int) t[1]);
            right = Math.max(right, (int) t[1] + font.getStringWidth(str));
        }
        dx = -left;
        dy = -lo;
        w = Math.max(w, right) + dx;
        h = Math.max(h, hi) + dy;
    }

    private void text(Element.Label l, int x, int y) {
        if (l == null || l.element.invisible) return;
        texts.add(new Object[] { l.toString(), x, y, MolColors.colorForElement(l.element) });
    }

    private static float[][] ringPoints(Ring r) {
        int cnt = r.indices.length;
        float[][] pts = new float[cnt][];
        pts[0] = new float[] { r.firstX, r.firstY };
        pts[1] = new float[] { r.nextX, r.nextY };
        double dx = r.nextX - r.firstX, dy = r.nextY - r.firstY, dz = 0, turn = 2 * Math.PI / cnt;
        for (int i = 2; i < cnt; i++) {
            double ox = dx, oy = dy, oz = dz;
            double c = Math.cos(turn), s = Math.sin(turn);
            double rx = dx * c - dy * s, ry = dx * s + dy * c, rz = dz;
            double len = Math.sqrt(ox * ox + oy * oy + oz * oz);
            double kx = ox / len, ky = oy / len, kz = oz / len;
            double ca = Math.cos(r.angle), sa = Math.sin(r.angle), dot = kx * rx + ky * ry + kz * rz;
            dx = rx * ca + (ky * rz - kz * ry) * sa + kx * dot * (1 - ca);
            dy = ry * ca + (kz * rx - kx * rz) * sa + ky * dot * (1 - ca);
            dz = rz * ca + (kx * ry - ky * rx) * sa + kz * dot * (1 - ca);
            pts[i] = new float[] { pts[i - 1][0] + (float) dx, pts[i - 1][1] + (float) dy };
        }
        return pts;
    }

    private void parens(Parens p, Map<Integer, Atom> atoms, FontRenderer font, int def, int scale,
            BiConsumer<Float, Float> toScaled, float[] sc) {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i : p.atoms) {
            Atom a = atoms.get(i);
            if (a == null) continue;
            toScaled.accept(a.x, a.y);
            float mw = width(font, a.main) / 2f, l = mw, r = mw, u = 1, d = LH + 1;
            if (a.right != null) r += 1 + width(font, a.right);
            if (a.left != null) l += 1 + width(font, a.left);
            if (a.above != null) {
                u += 1 + LH;
                float aw = width(font, a.above) / 2f;
                l = Math.max(l, aw);
                r = Math.max(r, aw);
            }
            if (a.below != null) {
                d += 1 + LH;
                float bw = width(font, a.below) / 2f;
                l = Math.max(l, bw);
                r = Math.max(r, bw);
            }
            x0 = Math.min(x0, sc[0] - l);
            x1 = Math.max(x1, sc[0] + r);
            y0 = Math.min(y0, sc[1] - u);
            y1 = Math.max(y1, sc[1] + d);
        }
        if (x1 < x0) return;
        java.util.Set<Integer> inside = new java.util.HashSet<>();
        for (int i : p.atoms) inside.add(i);
        float lsum = 0, rsum = 0;
        int ln = 0, rn = 0;
        for (Object o : mol.contents) {
            if (!(o instanceof Bond)) continue;
            Bond b = (Bond) o;
            boolean ia = inside.contains(b.a);
            if (ia == inside.contains(b.b)) continue;
            Atom in = atoms.get(ia ? b.a : b.b), out = atoms.get(ia ? b.b : b.a);
            if (in == null || out == null) continue;
            toScaled.accept(in.x, in.y);
            float ix = sc[0];
            toScaled.accept(out.x, out.y);
            float mx = (ix + sc[0]) / 2;
            if (mx < x0 - 2) {
                lsum += mx;
                ln++;
            } else if (mx > x1 + 2) {
                rsum += mx;
                rn++;
            }
        }
        int ax = ln > 0 ? Math.round(lsum / ln) + 2 : (int) x0 - 2, bx = rn > 0 ? Math.round(rsum / rn) - 2 : (int) x1 + 2;
        int ay = (int) y0 - 1, by = (int) y1 + 1;
        texts.add(new Object[] { p.sub, bx + 5, (int) y1 - 2, def });
        texts.add(new Object[] { p.sup, bx + 5, (int) y0 - 4, def });
        IntBinaryOperator c = (x, y) -> def;
        Pixel all = (x, y, k) -> true;
        line(ax - 2, ay, ax + 2, ay, all, c);
        line(ax - 2, by, ax + 2, by, all, c);
        line(bx + 2, ay, bx - 2, ay, all, c);
        line(bx + 2, by, bx - 2, by, all, c);
        line(ax - 2, ay, ax - 2, by, all, c);
        line(bx + 2, ay, bx + 2, by, all, c);
    }

    private void circle(Circle c, Map<Integer, Atom> atoms, int def,
            BiConsumer<Float, Float> toScaled, float[] sc, IntBinaryOperator ov) {
        float cx = 0, cy = 0;
        for (int i : c.atoms) {
            Atom a = atoms.get(i);
            if (a == null) return;
            cx += a.x;
            cy += a.y;
        }
        cx /= c.atoms.length;
        cy /= c.atoms.length;
        for (int part = 0; part < 128; part++) {
            double a = part / 64.0 * Math.PI, cos = Math.cos(a), sin = Math.sin(a);
            toScaled.accept((float) (c.m00 * cos + c.m10 * sin) + cx, (float) (c.m01 * cos + c.m11 * sin) + cy);
            int px = (int) sc[0], py = (int) sc[1] + LH / 2;
            put(px, py, ov != null ? ov.applyAsInt(px, py) : def);
        }
    }

    private void bond(Bond b, Map<Integer, Atom> atoms, Map<Atom, int[]> pos, FontRenderer font,
            IntBinaryOperator ov) {
        Atom a = atoms.get(b.a), z = atoms.get(b.b);
        if (a == null || z == null) return;
        int[] sa = pos.get(a), sz = pos.get(z);
        int sx0 = sa[0], sy0 = sa[1] + LH / 2, ex = sz[0], ey = sz[1] + LH / 2;
        boolean aInv = a.isInvisible(), zInv = z.isInvisible();
        int[] wa = widths(font, a), wz = widths(font, z);
        Pixel clear = (x, y, k) -> {
            if (aInv && zInv) return true;
            return !near(sx0, sy0, wa, aInv, x, y) && !near(ex, ey, wz, zInv, x, y);
        };
        float fdx = ex - sx0, fdy = ey - sy0, len = (float) Math.sqrt(fdx * fdx + fdy * fdy);
        int addX = Math.round(fdy / len * 2), addY = -Math.round(fdx / len * 2);
        int addHX = Math.round(fdy / len), addHY = -Math.round(fdx / len);
        int colA = MolColors.colorForElement(a.main.element), colB = MolColors.colorForElement(z.main.element);
        IntBinaryOperator color = ov != null ? ov : (x, y) -> {
            double da = Math.pow(x - sx0, 2) + Math.pow(y - sy0, 2), db = Math.pow(x - ex, 2) + Math.pow(y - ey, 2);
            return da < db ? colA : colB;
        };
        Pixel dotted = (x, y, k) -> clear.ok(x, y, k) && k % 2 < 1;

        List<int[]> targets = new ArrayList<>();
        List<int[]> tmp = new ArrayList<>();
        plot(addX * 3 / 2, addY * 3 / 2, -addX * 3 / 2, -addY * 3 / 2, tmp);
        for (int[] t : tmp) {
            targets.add(new int[] { t[0] / 2, t[1] / 2 });
            targets.add(new int[] { (t[0] + 1) / 2, t[1] / 2 });
            targets.add(new int[] { t[0] / 2, (t[1] + 1) / 2 });
            targets.add(new int[] { (t[0] + 1) / 2, (t[1] + 1) / 2 });
        }

        float px2 = -fdy, py2 = fdx, pl = (float) Math.sqrt(px2 * px2 + py2 * py2);
        int abX = Math.round(px2 / pl * 2 + ex), abY = Math.round(py2 / pl * 2 + ey);
        List<int[]> above = new ArrayList<>();
        plot(sx0, sy0, abX, abY, above);

        int thickness = 0;
        for (Line l : b.lines) thickness += l.thick ? 3 : 1;
        float starting = b.centered ? (thickness - 1) / 2f : (thickness - 1) / 2;
        int done = b.lines.length > 0 && b.lines[0].thick ? 1 : 0;
        for (int i = 0; i < b.lines.length; done += b.lines[i].thick ? 3 : 1, i++) {
            float delta = done - starting;
            float fl = (float) Math.floor(delta), frac = delta - fl;
            int sX = (int) fl * addX + (int) (frac * 2) * addHX, sY = (int) fl * addY + (int) (frac * 2) * addHY;
            switch (b.lines[i]) {
                case SOLID:
                    line(sx0 + sX, sy0 + sY, ex + sX, ey + sY, clear, color);
                    break;
                case DOTTED:
                    line(sx0 + sX, sy0 + sY, ex + sX, ey + sY, dotted, color);
                    break;
                case INWARD:
                    for (int j = 0; j < above.size(); j += 3) {
                        int[] ap = above.get(j);
                        float ax = ap[0] - sx0, ay = ap[1] - sy0, k = (fdx * ax + fdy * ay) / (fdx * fdx + fdy * fdy);
                        int bpx = Math.round((sx0 + fdx * k) * 2 - ap[0]), bpy = Math.round((sy0 + fdy * k) * 2 - ap[1]);
                        line(ap[0] + sX, ap[1] + sY, bpx + sX, bpy + sY, clear, color);
                    }
                    break;
                case OUTWARD:
                    for (int[] t : targets) line(sx0 + sX, sy0 + sY, ex + t[0] + sX, ey + t[1] + sY, clear, color);
                    break;
                case THICK:
                    for (int[] t : targets) line(sx0 + t[0] + sX, sy0 + t[1] + sY, ex + t[0] + sX, ey + t[1] + sY, clear, color);
                    break;
            }
        }
    }

    private static void plot(int x0, int y0, int x1, int y1, List<int[]> out) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            out.add(new int[] { x0, y0 });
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

    private static int[] widths(FontRenderer f, Atom a) {
        return new int[] { width(f, a.main), a.above == null ? -1 : width(f, a.above),
                a.right == null ? -1 : width(f, a.right), a.below == null ? -1 : width(f, a.below),
                a.left == null ? -1 : width(f, a.left) };
    }

    private static boolean near(int cx, int cy, int[] w, boolean inv, int x, int y) {
        int dx = Math.abs(cx - x), dy = Math.abs(cy - y), lh = LH * 2 / 3;
        if (dx < w[0] * 2 / 3 && !inv && dy < lh) return true;
        if (w[1] >= 0 && dx < w[1] * 2 / 3 && Math.abs(cy - LH - 1 - y) < lh) return true;
        if (w[3] >= 0 && dx < w[3] * 2 / 3 && Math.abs(cy + LH + 1 - y) < lh) return true;
        if (w[2] >= 0 && Math.abs(cx + (w[0] + w[2]) / 2 + 1 - x) < w[2] * 2 / 3 && dy < lh) return true;
        return w[4] >= 0 && Math.abs(cx - (w[0] + w[4]) / 2 - 1 - x) < w[4] * 2 / 3 && dy < lh;
    }

    @Override
    public void draw(int x, int y) {
        ensure();
        render(x + dx, y + dy, px, n, texts, false);
    }
}
