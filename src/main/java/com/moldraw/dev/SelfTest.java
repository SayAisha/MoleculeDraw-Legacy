package com.moldraw.dev;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.moldraw.MoleculeLibrary;
import com.moldraw.MoleculeLines;
import com.moldraw.config.ConfigState;
import com.moldraw.config.MolDrawConfig;
import com.moldraw.model.Molecule;
import com.moldraw.render.MoleculeRenderer;

// Dev only (-Dmoldraw.selftest=<dir>, built with -PwithSelfTest): checks the hooks and renders drawings to PNGs.
public final class SelfTest {

    private static final String[] MOLECULES = { "benzene", "ethanol", "toluene", "phenol", "paracetamol",
            "aspirin" };
    private static final int ZOOM = Integer.getInteger("moldraw.zoom", 5);

    private SelfTest() {}

    public static void run(String outDir) {
        try {
            resetConfig();
            prebuilt();
            checkMixin();
            checkPlaceholders();
            File dir = new File(outDir);
            dir.mkdirs();
            FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            java.util.Map<String, Molecule> mols = new java.util.LinkedHashMap<>();
            for (String name : MOLECULES) {
                try (Reader r = new InputStreamReader(
                        SelfTest.class.getResourceAsStream("/assets/moldraw/molecules/" + name + ".json"),
                        StandardCharsets.UTF_8)) {
                    mols.put(name, Molecule.parse(r));
                }
            }
            String extra = System.getProperty("moldraw.extra");
            boolean sweep = System.getProperty("moldraw.sweep") != null;
            if (extra != null) {
                File[] files = new File(extra).listFiles((d, n) -> n.endsWith(".json"));
                if (files != null) java.util.Arrays.sort(files);
                for (File f : files == null ? new File[0] : files) {
                    try (Reader r = new java.io.FileReader(f)) {
                        mols.put(f.getName().replace(".json", ""), Molecule.parse(r));
                    }
                }
            }
            MolDrawConfig.color.useMaterialColors = false;
            int wide = 0;
            long t0 = System.nanoTime();
            for (java.util.Map.Entry<String, Molecule> e : mols.entrySet()) {
                MoleculeRenderer mr = new MoleculeRenderer(e.getValue());
                if (!sweep && Integer.getInteger("moldraw.fit", 0) > 0) mr.fit(Integer.getInteger("moldraw.fit"));
                if (sweep) {
                    try {
                        int cap = Integer.getInteger("moldraw.fit", 216);
                        mr.fit(cap);
                        if (mr.width() > cap) wide++;
                        System.out.println("MOLDRAW-SWEEP " + e.getKey() + " " + mr.width() + "x" + mr.height());
                    } catch (RuntimeException ex) {
                        System.out.println("MOLDRAW-SWEEP " + e.getKey() + " FAILED " + ex);
                    }
                    continue;
                }
                for (String mode : System.getProperty("moldraw.modes", "default,cpk,circle").split(",")) {
                    MolDrawConfig.color.colors = !mode.equals("default");
                    MolDrawConfig.molecule.benzeneCircle = mode.equals("circle") ? MolDrawConfig.AromaticMode.CIRCLE
                            : MolDrawConfig.AromaticMode.DOUBLE_BONDS;
                    ConfigState.invalidate();
                    render(mr, new File(dir, e.getKey() + "_" + mode + ".png"));
                }
                System.out.println("MOLDRAW-SELFTEST " + e.getKey() + " size=" + mr.width() + "x" + mr.height());
            }
            if (sweep) System.out.println("MOLDRAW-SWEEP total=" + mols.size() + " wider than cap " + Integer.getInteger("moldraw.fit", 216) + "px: " + wide +
                    " layout ms=" + (System.nanoTime() - t0) / 1000000);
            hookup();
            alloys(dir);
            liveConfig(mols.values().iterator().next());
            MolDrawConfig.color.colors = true;
            MolDrawConfig.molecule.benzeneCircle = MolDrawConfig.AromaticMode.DOUBLE_BONDS;
            ConfigState.invalidate();
            configSweep(dir);
            offThread();
            reload();
            endToEnd(font, new File(dir, "e2e_obscure_tooltip.png"));
            vanillaFallback(font, new File(dir, "e2e_vanilla_after_obscure.png"));
            resetConfig();
            System.out.println("MOLDRAW-SELFTEST done");
        } catch (Throwable t) {
            System.out.println("MOLDRAW-SELFTEST FAILED " + t);
            t.printStackTrace(System.out);
        }
    }

    // lines built the way the game builds them, pushed through Obscure Tooltips' real renderer
    private static void endToEnd(FontRenderer font, File out) throws Exception {
        Class<?> renderer, graphicsCls, comp;
        try {
            renderer = Class.forName("dev.obscuria.tooltips.client.TooltipRenderer");
            graphicsCls = Class.forName("dev.obscuria.tooltips.client.render.GuiGraphics");
            comp = Class.forName("dev.obscuria.tooltips.client.component.TooltipComponent");
        } catch (ClassNotFoundException e) {
            System.out.println("MOLDRAW-SELFTEST e2e=SKIPPED (no Obscure Tooltips)");
            return;
        }
        Molecule m;
        try (Reader r = new InputStreamReader(
                SelfTest.class.getResourceAsStream("/assets/moldraw/molecules/aspirin.json"), StandardCharsets.UTF_8)) {
            m = Molecule.parse(r);
        }
        MoleculeRenderer mr = new MoleculeRenderer(m);
        int id = MoleculeLines.register(mr);
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add("\u00a7fCoal");
        int spaces = (mr.width() + 3) / 4, n = (mr.height() + 9) / 10;
        for (int i = 0; i < n; i++) lines.add("\u00a77" + MoleculeLines.make(id, i == 0, spaces));
        lines.add("\u00a77Burn Time: 01:20");
        lines.add("\u00a7eC9H8O4");
        java.util.List<Object> comps = new java.util.ArrayList<>();
        Method create = comp.getMethod("create", String.class);
        for (String l : lines) comps.add(create.invoke(null, l));
        Object graphics = graphicsCls.getConstructor(Minecraft.class).newInstance(Minecraft.getMinecraft());
        Method render = renderer.getMethod("render", graphicsCls, FontRenderer.class, java.util.List.class,
                java.util.List.class, int.class, int.class, int.class, int.class,
                net.minecraft.item.ItemStack.class);
        int w = 200, h = 200, z = 4;
        Minecraft mc = Minecraft.getMinecraft();
        Framebuffer fb = new Framebuffer(w * z, h * z, true);
        fb.bindFramebuffer(true);
        GlStateManager.clearColor(0.25f, 0.25f, 0.28f, 1f);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, w, h, 0, 1000, 3000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 0, -2000);
        GlStateManager.viewport(0, 0, w * z, h * z);
        Object result = null;
        for (int frame = 0; frame < 3; frame++) { // Obscure animates; let it settle
            result = render.invoke(null, graphics, font, lines, comps, 20, 20, w, h,
                    new net.minecraft.item.ItemStack(net.minecraft.init.Items.COAL));
            Thread.sleep(200);
        }
        ByteBuffer buf = BufferUtils.createByteBuffer(w * z * h * z * 4);
        GL11.glReadPixels(0, 0, w * z, h * z, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        fb.unbindFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);
        fb.deleteFramebuffer();
        BufferedImage img = new BufferedImage(w * z, h * z, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h * z; y++) {
            for (int x = 0; x < w * z; x++) {
                int i = ((h * z - 1 - y) * w * z + x) * 4;
                img.setRGB(x, y, (buf.get(i) & 255) << 16 | (buf.get(i + 1) & 255) << 8 | (buf.get(i + 2) & 255));
            }
        }
        ImageIO.write(img, "png", out);
        System.out.println("MOLDRAW-SELFTEST e2e rendered, render() returned " + result);
    }

    private static void checkMixin() throws Exception {
        Class<?> c;
        try {
            c = Class.forName("dev.obscuria.tooltips.client.component.TextComponent");
        } catch (ClassNotFoundException e) {
            System.out.println("MOLDRAW-SELFTEST mixin=SKIPPED (Obscure Tooltips not present)");
            return;
        }
        boolean applied = false;
        for (Method m : c.getDeclaredMethods()) if (m.getName().contains("moldraw$")) applied = true;
        System.out.println("MOLDRAW-SELFTEST mixin=" + (applied ? "APPLIED" : "NOT APPLIED"));
    }

    private static void checkPlaceholders() {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        String line = MoleculeLines.make(12, true, 9);
        int expected = 9 * font.getStringWidth(" ");
        String prefixed = "\u00a77" + line; // what vanilla's GuiScreen does to every non-title tooltip line
        System.out.println("MOLDRAW-SELFTEST placeholder with vanilla colour prefix: first=" +
                MoleculeLines.isFirst(prefixed) + " renderer=" + (MoleculeLines.rendererOf(prefixed) != null));
        System.out.println("MOLDRAW-SELFTEST placeholder width=" + font.getStringWidth(line) + " expected=" + expected +
                " first=" + MoleculeLines.isFirst(line) + " cont=" + MoleculeLines.isFirst(MoleculeLines.make(12, false, 9)));
    }

    private static void alloys(File dir) throws Exception {
        MolDrawConfig.color.colors = true;
        ConfigState.invalidate();
        File od = new File(dir, "alloys");
        od.mkdirs();
        int n = 0;
        try (Reader r = new java.io.InputStreamReader(SelfTest.class.getResourceAsStream("/assets/moldraw/alloys.json"), "UTF-8")) {
            for (String id : new com.google.gson.Gson().fromJson(r, String[].class)) {
                gregtech.api.unification.material.Material m = gregtech.api.GregTechAPI.materialManager.getMaterial(id);
                if (m == null) {
                    System.out.println("MOLDRAW-SELFTEST alloy missing " + id);
                    continue;
                }
                com.moldraw.render.AlloyRenderer ar = new com.moldraw.render.AlloyRenderer(m);
                render(ar, new File(od, id.replace(':', '_') + ".png"));
                n++;
            }
        }
        System.out.println("MOLDRAW-SELFTEST alloys rendered " + n);
        File jd = new File(dir, "jei");
        jd.mkdirs();
        for (String id : new String[] { "gregtech:aspirin", "gregtech:bronze", "gregtech:benzene", "gregtech:polyethylene", "gregtech:stainless_steel" }) {
            gregtech.api.unification.material.Material m = gregtech.api.GregTechAPI.materialManager.getMaterial(id);
            if (m == null) continue;
            com.moldraw.jei.MolDrawJei.Entry e = new com.moldraw.jei.MolDrawJei.Entry(m);
            render(com.moldraw.jei.MolDrawJei.W, com.moldraw.jei.MolDrawJei.H, () -> e.drawInfo(Minecraft.getMinecraft(), com.moldraw.jei.MolDrawJei.W, com.moldraw.jei.MolDrawJei.H, 0, 0), 0.78f, 0.78f, 0.78f, new File(jd, id.replace(':', '_') + ".png"));
            if (id.equals("gregtech:benzene")) {
                render(com.moldraw.jei.MolDrawJei.W, com.moldraw.jei.MolDrawJei.H, () -> e.drawInfo(Minecraft.getMinecraft(), com.moldraw.jei.MolDrawJei.W, com.moldraw.jei.MolDrawJei.H, 50, 60), 0.78f, 0.78f, 0.78f, new File(jd, "hover.png"));
                System.out.println("MOLDRAW-SELFTEST jei tooltip " + e.getTooltipStrings(50, 60) + " outside " + e.getTooltipStrings(50, 5));
                net.minecraft.client.gui.GuiScreen prev = Minecraft.getMinecraft().currentScreen;
                boolean c = e.handleClick(Minecraft.getMinecraft(), 50, 60, 1);
                System.out.println("MOLDRAW-SELFTEST jei click handled=" + c + " screen=" + (Minecraft.getMinecraft().currentScreen == null ? "none" : Minecraft.getMinecraft().currentScreen.getClass().getName()));
                Minecraft.getMinecraft().currentScreen = prev;
            }
        }
    }

    private static void hookup() {
        net.minecraft.item.ItemStack st = gregtech.api.unification.OreDictUnifier.get(gregtech.api.unification.ore.OrePrefix.dust, gregtech.api.unification.material.Materials.Polyethylene);
        java.util.List<String> tip = new java.util.ArrayList<>(java.util.Arrays.asList("Name", "State: Solid"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.ItemTooltipEvent(st, null, tip, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
        System.out.println("MOLDRAW-SELFTEST item hook: stack=" + st.getDisplayName() + " lines=" + tip.size() + " first=" + MoleculeLines.isFirst(tip.size() > 1 ? tip.get(1) : "") + " last=" + tip.get(tip.size() - 1));
        java.util.List<String> fl = gregtech.api.util.FluidTooltipUtil.getFluidTooltip(gregtech.api.unification.material.Materials.Ethanol.getFluid());
        System.out.println("MOLDRAW-SELFTEST fluid hook: lines=" + fl.size() + " first=" + (fl.isEmpty() ? "-" : MoleculeLines.isFirst(fl.get(0))) + " last=" + fl.get(fl.size() - 1));
        java.util.List<String> water = gregtech.api.util.FluidTooltipUtil.getFluidTooltip(gregtech.api.unification.material.Materials.Water.getFluid());
        System.out.println("MOLDRAW-SELFTEST fluid without drawing: " + water);
        MolDrawConfig.onlyShowOnShift = true;
        tip = new java.util.ArrayList<>(java.util.Arrays.asList("Name", "State: Solid"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.ItemTooltipEvent(st, null, tip, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
        java.util.List<String> alloyTip = MoleculeLibrary.lines(gregtech.api.unification.material.Materials.StainlessSteel);
        MolDrawConfig.onlyShowOnShift = false;
        System.out.println("MOLDRAW-SELFTEST shift hint: " + tip + " alloy=" + alloyTip);
        MolDrawConfig.molecule.showMolecules = false;
        tip = new java.util.ArrayList<>(java.util.Arrays.asList("Name", "State: Solid"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.ItemTooltipEvent(st, null, tip, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
        MolDrawConfig.molecule.showMolecules = true;
        System.out.println("MOLDRAW-SELFTEST showMolecules=false lines=" + tip.size());
    }

    // the dev config file keeps whatever the last run left in it
    private static void resetConfig() {
        MolDrawConfig.enabled = true;
        MolDrawConfig.onlyShowOnShift = false;
        MolDrawConfig.color.colors = true;
        MolDrawConfig.color.useMaterialColors = true;
        MolDrawConfig.color.defaultColor = "§e";
        MolDrawConfig.color.minimumBrightness = 0.1;
        MolDrawConfig.molecule.showMolecules = true;
        MolDrawConfig.molecule.moleculeScale = 20;
        MolDrawConfig.molecule.benzeneCircle = MolDrawConfig.AromaticMode.DOUBLE_BONDS;
        MolDrawConfig.alloy.showAlloys = true;
        MolDrawConfig.alloy.pieChartRadius = 32;
        MolDrawConfig.alloy.recursive = true;
        MolDrawConfig.alloy.partsByMass = true;
        MolDrawConfig.fun.aromanticBenzene = false;
        MolDrawConfig.debug.debugMode = false;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.fml.client.event.ConfigChangedEvent.OnConfigChangedEvent(com.moldraw.Tags.MODID, null, true, false));
    }

    private static void offThread() throws Exception {
        Object[] got = new Object[2];
        Thread t = new Thread(() -> {
            try {
                got[0] = MoleculeLibrary.lines(gregtech.api.unification.material.Materials.Ethanol);
                got[1] = gregtech.api.util.FluidTooltipUtil.getFluidTooltip(gregtech.api.unification.material.Materials.Ethanol.getFluid());
            } catch (Throwable e) {
                got[0] = e;
            }
        });
        t.start();
        t.join();
        boolean placeholder = got[1] instanceof java.util.List &&
                ((java.util.List<?>) got[1]).stream().anyMatch(l -> MoleculeLines.isPlaceholder((String) l));
        System.out.println("MOLDRAW-SELFTEST off-thread: lines=" + got[0] + " fluid placeholder=" + placeholder);
    }

    private static void reload() throws Exception {
        java.lang.reflect.Field f = MoleculeLines.class.getDeclaredField("RENDERERS");
        f.setAccessible(true);
        int before = ((java.util.List<?>) f.get(null)).size();
        Object old = MoleculeLibrary.image(gregtech.api.unification.material.Materials.Polyethylene);
        Minecraft.getMinecraft().refreshResources();
        int after = ((java.util.List<?>) f.get(null)).size();
        Object now = MoleculeLibrary.image(gregtech.api.unification.material.Materials.Polyethylene);
        System.out.println("MOLDRAW-SELFTEST reload: new instance=" + (old != now) + " old still registered=" +
                ((java.util.List<?>) f.get(null)).contains(old));
        net.minecraft.item.ItemStack st = gregtech.api.unification.OreDictUnifier.get(gregtech.api.unification.ore.OrePrefix.dust, gregtech.api.unification.material.Materials.Polyethylene);
        java.util.List<String> tip = new java.util.ArrayList<>(java.util.Arrays.asList("Name", "State: Solid"));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.ItemTooltipEvent(st, null, tip, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
        System.out.println("MOLDRAW-SELFTEST reload: renderers " + before + " -> " + after + " -> " +
                ((java.util.List<?>) f.get(null)).size() + " first=" + MoleculeLines.isFirst(tip.get(1)) +
                " renderer=" + (MoleculeLines.rendererOf(tip.get(1)) != null));
    }

    private static void prebuilt() throws Exception {
        java.lang.reflect.Field f = MoleculeLines.class.getDeclaredField("RENDERERS");
        f.setAccessible(true);
        java.lang.reflect.Field c = MoleculeLibrary.class.getDeclaredField("CACHE");
        c.setAccessible(true);
        System.out.println("MOLDRAW-SELFTEST before test: laid out=" + ((java.util.List<?>) f.get(null)).size() +
                " cached lookups=" + ((java.util.Map<?, ?>) c.get(null)).size());
    }

    // one molecule and one alloy per option flip, so each option can be checked by eye
    private static void configSweep(File dir) throws Exception {
        File od = new File(dir, "config");
        od.mkdirs();
        Molecule m;
        try (Reader r = new InputStreamReader(
                SelfTest.class.getResourceAsStream("/assets/moldraw/molecules/aspirin.json"), StandardCharsets.UTF_8)) {
            m = Molecule.parse(r);
        }
        MoleculeRenderer mr = new MoleculeRenderer(m);
        gregtech.api.unification.material.Material steel = gregtech.api.unification.material.Materials.BlackSteel;
        com.moldraw.render.AlloyRenderer ar = new com.moldraw.render.AlloyRenderer(steel);
        MolDrawConfig.color.useMaterialColors = true;
        String[] cases = { "defaults", "colors=false", "defaultColor=#55FFFF", "defaultColor=bogus",
                "minimumBrightness=0", "minimumBrightness=1", "moleculeScale=10", "moleculeScale=50", "debugMode",
                "aromanticBenzene", "pieChartRadius=25", "pieChartRadius=50", "recursive=false", "partsByMass=false",
                "useMaterialColors=false", "useMaterialColors=false,colors=false" };
        for (String c : cases) {
            MolDrawConfig.ColorConfig col = MolDrawConfig.color;
            for (String kv : c.split(",")) {
                String k = kv.split("=")[0], v = kv.contains("=") ? kv.split("=")[1] : "true";
                switch (k) {
                    case "colors": col.colors = Boolean.parseBoolean(v); break;
                    case "defaultColor": col.defaultColor = v; break;
                    case "minimumBrightness": col.minimumBrightness = Double.parseDouble(v); break;
                    case "useMaterialColors": col.useMaterialColors = Boolean.parseBoolean(v); break;
                    case "moleculeScale": MolDrawConfig.molecule.moleculeScale = Integer.parseInt(v); break;
                    case "debugMode": MolDrawConfig.debug.debugMode = true; break;
                    case "aromanticBenzene": MolDrawConfig.fun.aromanticBenzene = true; break;
                    case "pieChartRadius": MolDrawConfig.alloy.pieChartRadius = Integer.parseInt(v); break;
                    case "recursive": MolDrawConfig.alloy.recursive = Boolean.parseBoolean(v); break;
                    case "partsByMass": MolDrawConfig.alloy.partsByMass = Boolean.parseBoolean(v); break;
                    default: break;
                }
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.fml.client.event.ConfigChangedEvent.OnConfigChangedEvent(com.moldraw.Tags.MODID, null, true, false));
            String name = c.replace('=', '_').replace(',', '+').replace("#", "");
            render(mr, new File(od, name + "_aspirin.png"));
            render(ar, new File(od, name + "_black_steel.png"));
            System.out.println("MOLDRAW-SELFTEST config " + c + ": aspirin " + mr.width() + "x" + mr.height() +
                    ", black_steel " + ar.width() + "x" + ar.height() + " parts=" + com.moldraw.AlloyData.components(steel).size());
            resetConfig();
        }
        mr.fit(60);
        System.out.println("MOLDRAW-SELFTEST fit(60): aspirin " + mr.width() + "x" + mr.height());
        render(mr, new File(od, "fit60_aspirin.png"));
    }

    // a fluid-style tooltip (empty stack, so Obscure leaves it to vanilla) right after Obscure drew one
    private static void vanillaFallback(FontRenderer font, File out) throws Exception {
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add("Ethanol");
        lines.addAll(MoleculeLibrary.lines(gregtech.api.unification.material.Materials.Ethanol));
        lines.add("\u00a77Liquid");
        render(160, 120, () -> net.minecraftforge.fml.client.config.GuiUtils.drawHoveringText(
                net.minecraft.item.ItemStack.EMPTY, lines, 4, 16, 160, 120, -1, font), 0.25f, 0.25f, 0.28f, out);
        System.out.println("MOLDRAW-SELFTEST vanilla fallback rendered " + lines.size() + " lines");
    }

    private static void liveConfig(Molecule m) {
        if (new com.moldraw.config.ConfigGuiFactory().createConfigGui(null) == null) throw new IllegalStateException("no config gui");
        MolDrawConfig.molecule.moleculeScale = 20;
        ConfigState.invalidate();
        MoleculeRenderer mr = new MoleculeRenderer(m);
        int before = mr.width();
        MolDrawConfig.molecule.moleculeScale = 30;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.fml.client.event.ConfigChangedEvent.OnConfigChangedEvent(com.moldraw.Tags.MODID, null, true, false));
        System.out.println("MOLDRAW-SELFTEST live config width " + before + " -> " + mr.width());
        MolDrawConfig.molecule.moleculeScale = 20;
        ConfigState.invalidate();
    }

    private static void render(com.moldraw.render.TooltipImage mr, File out) throws Exception {
        render(mr.width() + 4, mr.height() + 4, () -> mr.draw(2, 2), 16 / 255f, 0f, 16 / 255f, out);
    }

    private static void render(int w, int h, Runnable draw, float cr, float cg, float cb, File out) throws Exception {
        int pw = w * ZOOM, ph = h * ZOOM;
        Minecraft mc = Minecraft.getMinecraft();
        Framebuffer fb = new Framebuffer(pw, ph, true);
        fb.bindFramebuffer(true);
        GlStateManager.clearColor(cr, cg, cb, 1f);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, w, h, 0, 1000, 3000);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 0, -2000);
        GlStateManager.viewport(0, 0, pw, ph);
        draw.run();
        ByteBuffer buf = BufferUtils.createByteBuffer(pw * ph * 4);
        GL11.glReadPixels(0, 0, pw, ph, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        fb.unbindFramebuffer();
        mc.getFramebuffer().bindFramebuffer(true);
        fb.deleteFramebuffer();
        BufferedImage img = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < ph; y++) {
            for (int x = 0; x < pw; x++) {
                int i = ((ph - 1 - y) * pw + x) * 4;
                img.setRGB(x, y, (buf.get(i) & 255) << 16 | (buf.get(i + 1) & 255) << 8 | (buf.get(i + 2) & 255));
            }
        }
        ImageIO.write(img, "png", out);
    }
}
