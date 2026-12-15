package com.moldraw.jei;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import org.lwjgl.input.Keyboard;

import com.moldraw.AlloyData;
import com.moldraw.AlloyData.Seg;
import com.moldraw.MolDraw;
import com.moldraw.MoleculeLibrary;
import com.moldraw.Tags;
import com.moldraw.config.ConfigState;
import com.moldraw.render.TooltipImage;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.common.items.MetaItems;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.IRecipeWrapper;

@JEIPlugin
public class MolDrawJei implements IModPlugin {

    public static final String UID = "moldraw:molecules";
    public static final int W = 188, H = 140;

    private static IJeiRuntime runtime;
    private static Entry hovered;
    private static KeyBinding recipeKey, usesKey;

    @Override
    public void registerCategories(IRecipeCategoryRegistration reg) {
        reg.addRecipeCategories(new Category(reg.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void register(IModRegistry reg) {
        List<Material> mats = new ArrayList<>();
        for (Material m : GregTechAPI.materialManager.getRegisteredMaterials()) {
            if (MoleculeLibrary.has(m)) mats.add(m);
        }
        mats.sort(Comparator.comparing(Material::getLocalizedName));
        List<Entry> entries = new ArrayList<>(mats.size());
        for (Material m : mats) entries.add(new Entry(m));
        reg.addRecipes(entries, UID);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime rt) {
        if (runtime == null) MinecraftForge.EVENT_BUS.register(new Keys());
        runtime = rt;
        for (KeyBinding k : Minecraft.getMinecraft().gameSettings.keyBindings) {
            if ("key.jei.showRecipe".equals(k.getKeyDescription())) recipeKey = k;
            else if ("key.jei.showUses".equals(k.getKeyDescription())) usesKey = k;
        }
    }

    public static final class Keys {

        @SubscribeEvent
        public void onDraw(GuiScreenEvent.DrawScreenEvent.Pre e) {
            hovered = null;
        }

        @SubscribeEvent
        public void onOpen(GuiOpenEvent e) {
            hovered = null;
        }

        @SubscribeEvent
        public void onKey(GuiScreenEvent.KeyboardInputEvent.Pre e) {
            if (hovered == null || !Keyboard.getEventKeyState() || e.getGui() != runtime.getRecipesGui()) return;
            if (runtime.getIngredientListOverlay().hasKeyboardFocus()) return;
            int key = Keyboard.getEventKey();
            if (recipeKey != null && recipeKey.isActiveAndMatches(key)) {
                if (hovered.show(IFocus.Mode.OUTPUT)) e.setCanceled(true);
            } else if (usesKey != null && usesKey.isActiveAndMatches(key)) {
                if (hovered.show(IFocus.Mode.INPUT)) e.setCanceled(true);
            }
        }
    }

    static final class Category implements IRecipeCategory<Entry> {
        private final IDrawable background, icon;

        Category(IGuiHelper gui) {
            background = gui.createBlankDrawable(W, H);
            icon = gui.createDrawableIngredient(MetaItems.FLUID_CELL.getStackForm());
        }

        @Override
        public String getUid() {
            return UID;
        }

        @Override
        public String getTitle() {
            return I18n.format("moldraw.jei.title");
        }

        @Override
        public String getModName() {
            return Tags.MODNAME;
        }

        @Override
        public IDrawable getBackground() {
            return background;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayout layout, Entry e, IIngredients ing) {}
    }

    public static final class Entry implements IRecipeWrapper {
        private final Material material;
        private final List<ItemStack> items = new ArrayList<>();
        private final List<FluidStack> fluids = new ArrayList<>();
        private final List<Object[]> formula = new ArrayList<>();
        private int formulaVersion = -1, formulaX;
        private boolean broken;

        public Entry(Material m) {
            material = m;
            for (OrePrefix p : new OrePrefix[] { OrePrefix.dust, OrePrefix.ingot }) {
                ItemStack s = OreDictUnifier.get(p, m);
                if (!s.isEmpty()) items.add(s);
            }
            Fluid fluid = m.hasFluid() ? m.getFluid() : null;
            if (fluid != null) fluids.add(new FluidStack(fluid, 1000));
        }

        @Override
        public void getIngredients(IIngredients ing) {
            if (!items.isEmpty()) {
                ing.setInputs(VanillaTypes.ITEM, items);
                ing.setOutputs(VanillaTypes.ITEM, items);
            }
            if (!fluids.isEmpty()) {
                ing.setInputs(VanillaTypes.FLUID, fluids);
                ing.setOutputs(VanillaTypes.FLUID, fluids);
            }
        }

        boolean show(IFocus.Mode mode) {
            boolean fluidFirst = !fluids.isEmpty() && (items.isEmpty() || !material.hasProperty(PropertyKey.DUST));
            Object ing = fluidFirst ? fluids.get(0) : !items.isEmpty() ? items.get(0) : null;
            if (runtime == null || ing == null) return false;
            runtime.getRecipesGui().show(runtime.getRecipeRegistry().createFocus(mode, ing));
            return true;
        }

        private static boolean inside(int mx, int my) {
            return mx >= 0 && mx < W && my >= 13 && my < H;
        }

        @Override
        public boolean handleClick(Minecraft mc, int mx, int my, int button) {
            if (!inside(mx, my) || button > 1) return false;
            return show(button == 0 ? IFocus.Mode.OUTPUT : IFocus.Mode.INPUT);
        }

        @Override
        public List<String> getTooltipStrings(int mx, int my) {
            List<String> out = new ArrayList<>();
            if (!inside(mx, my) || items.isEmpty() && fluids.isEmpty()) return out;
            out.add(material.getLocalizedName());
            out.add("\u00a77" + I18n.format("moldraw.jei.recipes", key(recipeKey, "R")));
            out.add("\u00a77" + I18n.format("moldraw.jei.uses", key(usesKey, "U")));
            return out;
        }

        private static String key(KeyBinding k, String def) {
            return k == null ? def : k.getDisplayName();
        }

        @Override
        public void drawInfo(Minecraft mc, int w, int h, int mx, int my) {
            FontRenderer font = mc.fontRenderer;
            boolean hover = inside(mx, my);
            if (hover) hovered = this;
            Gui.drawRect(0, 13, W, H, 0xFF100010);
            Gui.drawRect(1, 14, W - 1, H - 1, hover ? 0xFF5A3C8C : 0xFF1C0A3C);
            Gui.drawRect(2, 15, W - 2, H - 2, 0xFF100010);
            String name = material.getLocalizedName();
            font.drawString(name, (W - font.getStringWidth(name)) / 2, 2, 0x404040);
            TooltipImage img = MoleculeLibrary.image(material);
            if (img == null || broken) return;
            try {
                int top = 17, bottom = H - 14, iw = img.width(), ih = img.height();
                float s = Math.min(1f, Math.min((W - 8f) / iw, (bottom - top) / (float) ih));
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate((W - iw * s) / 2f, top + (bottom - top - ih * s) / 2f, 0);
                    GlStateManager.scale(s, s, 1f);
                    img.draw(0, 0);
                } finally {
                    GlStateManager.popMatrix();
                }
                if (formulaVersion != ConfigState.version()) buildFormula(font);
                TooltipImage.drawTexts(formulaX, H - 12, formula, false);
            } catch (RuntimeException e) {
                broken = true;
                MolDraw.LOG.error("cannot draw JEI page for {}", material.getRegistryName(), e);
            }
        }

        private void buildFormula(FontRenderer font) {
            formulaVersion = ConfigState.version();
            formula.clear();
            List<MaterialStack> comps = material.getMaterialComponents();
            if (comps == null || comps.isEmpty()) return;
            List<Seg> segs = new ArrayList<>();
            AlloyData.formula(new MaterialStack(material, 1), true, segs);
            int x = 0;
            for (Seg g : segs) {
                formula.add(new Object[] { g.text, x, 0, g.color });
                x += font.getStringWidth(g.text);
            }
            formulaX = (W - x) / 2;
        }
    }
}
