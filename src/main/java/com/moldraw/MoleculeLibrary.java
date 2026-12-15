package com.moldraw;

import java.io.FileNotFoundException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import com.moldraw.config.ConfigState;
import com.moldraw.config.MolDrawConfig;
import com.moldraw.model.Molecule;
import com.moldraw.render.AlloyRenderer;
import com.moldraw.render.MoleculeRenderer;
import com.moldraw.render.TooltipImage;

import gregtech.api.unification.material.Material;

public final class MoleculeLibrary {

    private static final int LINE_HEIGHT = 10;
    private static final double MAX_SCREEN_FRACTION = 0.45;
    private static final TooltipImage NONE = new MoleculeRenderer(new Molecule());
    private static final Map<Material, TooltipImage> CACHE = new HashMap<>();

    private MoleculeLibrary() {}

    public static void init() {
        ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager()).registerReloadListener(rm -> {
            CACHE.clear();
            MoleculeLines.clear();
            AlloyData.invalidate();
            ConfigState.invalidate();
        });
    }

    // the drawing for a material, ignoring the show* toggles
    public static TooltipImage image(Material m) {
        TooltipImage r = CACHE.get(m);
        if (r == null) {
            r = load(m.getResourceLocation());
            if (r == NONE && AlloyData.isAlloy(m)) r = new AlloyRenderer(m);
            CACHE.put(m, r);
        }
        return r == NONE ? null : r;
    }

    public static boolean has(Material m) {
        return image(m) != null;
    }

    public static TooltipImage get(Material m) {
        TooltipImage r = image(m);
        if (r == null) return null;
        boolean shown = r instanceof AlloyRenderer ? MolDrawConfig.alloy.showAlloys : MolDrawConfig.molecule.showMolecules;
        return shown ? r : null;
    }

    private static TooltipImage load(ResourceLocation rl) {
        ResourceLocation file = new ResourceLocation(rl.getNamespace(), "molecules/" + rl.getPath() + ".json");
        try (IResource res = Minecraft.getMinecraft().getResourceManager().getResource(file)) {
            return new MoleculeRenderer(Molecule.parse(new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8)));
        } catch (FileNotFoundException e) {
            return NONE;
        } catch (Exception e) {
            MolDraw.LOG.error("bad molecule file {}", file, e);
            return NONE;
        }
    }

    public static List<String> lines(Material material) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!MolDrawConfig.enabled || MoleculeLines.isDisabled() || !mc.isCallingFromMinecraftThread()) {
            return Collections.emptyList();
        }
        TooltipImage img = get(material);
        if (img == null) return Collections.emptyList();
        List<String> out = layout(mc, material, img);
        if (!out.isEmpty() && MolDrawConfig.onlyShowOnShift && !GuiScreen.isShiftKeyDown()) {
            String key = img instanceof AlloyRenderer ? "moldraw.tooltip.shift.alloy" : "moldraw.tooltip.shift.molecule";
            return Collections.singletonList(I18n.format(key));
        }
        return out;
    }

    private static List<String> layout(Minecraft mc, Material material, TooltipImage img) {
        try {
            int cap = (int) (new ScaledResolution(mc).getScaledWidth() * MAX_SCREEN_FRACTION);
            List<String> cached = img.cachedLines(cap);
            if (cached != null) return cached;
            img.fit(cap);
            List<String> out;
            if (img.width() > cap) {
                out = Collections.emptyList();
            } else {
                int spaceWidth = mc.fontRenderer.getStringWidth(" ");
                int spaces = Math.max(1, (img.width() + spaceWidth - 1) / spaceWidth);
                int id = MoleculeLines.register(img);
                int n = (img.height() + LINE_HEIGHT - 1) / LINE_HEIGHT;
                out = new ArrayList<>(n);
                for (int i = 0; i < n; i++) out.add(MoleculeLines.make(id, i == 0, spaces));
                out = Collections.unmodifiableList(out);
            }
            img.cacheLines(cap, out);
            return out;
        } catch (RuntimeException e) {
            // a broken drawing must not take the whole tooltip (or the game) down with it
            MolDraw.LOG.error("cannot lay out drawing for {}", material.getRegistryName(), e);
            CACHE.put(material, NONE);
            return Collections.emptyList();
        }
    }
}
