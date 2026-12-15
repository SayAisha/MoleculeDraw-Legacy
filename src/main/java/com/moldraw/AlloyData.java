package com.moldraw;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import com.google.common.math.LongMath;
import com.google.gson.Gson;
import com.moldraw.config.ConfigState;
import com.moldraw.config.MolDrawConfig;
import com.moldraw.model.Element;
import com.moldraw.render.MolColors;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.stack.MaterialStack;

public final class AlloyData {

    public static final class Part {
        public final Material material;
        public final long count;

        Part(Material material, long count) {
            this.material = material;
            this.count = count;
        }
    }

    public static final class Seg {
        public final String text;
        public final int color;

        public Seg(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    private static final Map<Material, List<Part>> CACHE = new HashMap<>();
    private static int cacheVersion = -1;
    private static Set<String> ids;

    private AlloyData() {}

    public static void invalidate() {
        CACHE.clear();
        ids = null;
    }

    public static boolean isAlloy(Material m) {
        if (ids == null) {
            ids = new HashSet<>();
            try (IResource res = Minecraft.getMinecraft().getResourceManager()
                    .getResource(new ResourceLocation(Tags.MODID, "alloys.json"));
                 InputStreamReader r = new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8)) {
                Collections.addAll(ids, new Gson().fromJson(r, String[].class));
            } catch (Exception e) {
                MolDraw.LOG.error("cannot read alloys.json", e);
            }
        }
        return ids.contains(m.getRegistryName());
    }

    // parts depend on the recursive/partsByMass options, so drop them when the config changes
    public static List<Part> components(Material m) {
        if (cacheVersion != ConfigState.version()) {
            CACHE.clear();
            cacheVersion = ConfigState.version();
        }
        List<Part> c = CACHE.get(m);
        if (c == null) {
            c = derive(m);
            CACHE.put(m, c);
        }
        return c;
    }

    private static long[] simplify(long a, long b) {
        long g = LongMath.gcd(a, b);
        return new long[] { a / g, b / g };
    }

    private static List<Part> derive(Material m) {
        List<MaterialStack> comps = m.getMaterialComponents();
        List<Part> single = new ArrayList<>();
        single.add(new Part(m, 1));
        if (comps == null || comps.isEmpty()) return single;
        // exact fractions {numerator, denominator} per base material
        Map<Material, long[]> got = new LinkedHashMap<>();
        for (MaterialStack c : comps) {
            if (c.amount <= 0) continue;
            if (MolDrawConfig.alloy.recursive) {
                List<Part> inner = components(c.material);
                long total = 0;
                for (Part p : inner) total += p.count;
                if (total <= 0) continue;
                for (Part p : inner) {
                    long[] prev = got.get(p.material);
                    got.put(p.material, prev == null ? simplify(p.count * c.amount, total)
                            : simplify(prev[0] * total + p.count * prev[1], total * prev[1]));
                }
            } else {
                long[] prev = got.get(c.material);
                got.put(c.material, prev == null ? new long[] { c.amount, 1 }
                        : simplify(prev[0] + c.amount * prev[1], prev[1]));
            }
        }
        if (got.isEmpty()) return single;
        long lcm = 1;
        for (long[] f : got.values()) lcm = lcm * f[1] / LongMath.gcd(lcm, f[1]);
        List<Part> out = new ArrayList<>();
        for (Map.Entry<Material, long[]> e : got.entrySet()) out.add(new Part(e.getKey(), e.getValue()[0] * lcm / e.getValue()[1]));
        out.sort(Comparator.comparingLong((Part p) -> -weight(p)).thenComparing(p -> p.material.getChemicalFormula()));
        return out;
    }

    public static long weight(Part p) {
        return MolDrawConfig.alloy.partsByMass ? p.count * p.material.getMass() : p.count;
    }

    public static int color(Material m) {
        return MolColors.lighten(m.getMaterialRGB() | 0xFF000000);
    }

    public static void formula(MaterialStack stack, boolean top, List<Seg> out) {
        Material m = stack.material;
        if (m.isElement()) {
            Element e = Element.create(m.getChemicalFormula());
            int c;
            if (MolDrawConfig.color.useMaterialColors) c = color(m);
            else if (e.colorKind != Element.ColorKind.NONE) c = MolColors.colorForElement(e);
            else if (MolDrawConfig.color.colors) c = color(m);
            else c = MolColors.lighten(MolColors.defaultColor());
            out.add(new Seg(sub(m.getChemicalFormula(), stack.amount), MolColors.readable(c)));
            return;
        }
        List<MaterialStack> comps = m.getMaterialComponents();
        if (comps == null || comps.isEmpty()) {
            out.add(new Seg(sub(m.getChemicalFormula(), stack.amount), 0xFFFFFFFF));
            return;
        }
        boolean paren = !top && comps.size() > 1;
        if (paren) out.add(new Seg("(", 0xFFFFFFFF));
        for (MaterialStack c : comps) formula(c, false, out);
        if (paren) out.add(new Seg(")", 0xFFFFFFFF));
        if (stack.amount > 1) out.add(new Seg(sub("", stack.amount), 0xFFFFFFFF));
    }

    private static String sub(String s, long n) {
        if (n <= 1) return s;
        StringBuilder sb = new StringBuilder(s);
        for (char ch : Long.toString(n).toCharArray()) sb.appendCodePoint(ch + '₀' - '0');
        return sb.toString();
    }
}
