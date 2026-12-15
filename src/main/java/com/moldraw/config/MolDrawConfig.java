package com.moldraw.config;

import net.minecraftforge.common.config.Config;

import com.moldraw.Tags;

@Config(modid = Tags.MODID, name = "moldraw")
@Config.LangKey("moldraw.config.title")
public class MolDrawConfig {
    @Config.Comment("Turns the whole mod on or off.")
    public static boolean enabled = true;

    @Config.Comment("Only show the drawing while Shift is held; otherwise show a hint line instead.")
    public static boolean onlyShowOnShift = true;

    @Config.Comment("Colours.")
    public static final ColorConfig color = new ColorConfig();

    @Config.Comment("Molecule drawings.")
    public static final MoleculeConfig molecule = new MoleculeConfig();

    @Config.Comment("Alloy composition charts.")
    public static final AlloyConfig alloy = new AlloyConfig();

    @Config.Comment("Silly options.")
    public static final FunConfig fun = new FunConfig();

    @Config.Comment("Developer options.")
    public static final DebugConfig debug = new DebugConfig();

    public static class ColorConfig {
        @Config.Comment("Colour atoms by element (CPK). With this off atoms use the default colour.")
        public boolean colors = true;

        @Config.Comment("Colour element symbols in alloy formulas with the GregTech material colour instead of the CPK colour.")
        public boolean useMaterialColors = true;

        @Config.Comment("Default colour: a Minecraft colour code like §e, or a hex colour like #FFFF55.")
        public String defaultColor = "§e";

        @Config.Comment("Colours darker than this brightness are brightened so they stay readable on the tooltip.")
        @Config.RangeDouble(min = 0, max = 1)
        public double minimumBrightness = 0.1;
    }

    public static class MoleculeConfig {
        @Config.Comment("Draw molecules.")
        public boolean showMolecules = true;

        @Config.Comment("Pixels per bond length. Larger values draw bigger molecules.")
        @Config.RangeInt(min = 10, max = 50)
        public int moleculeScale = 20;

        @Config.Comment({ "How benzene rings are drawn:", "DOUBLE_BONDS = alternating double bonds (Kekule)",
                "CIRCLE = a circle inside the ring (Thiele)" })
        public AromaticMode benzeneCircle = AromaticMode.DOUBLE_BONDS;
    }

    public enum AromaticMode {
        DOUBLE_BONDS,
        CIRCLE
    }

    public static class AlloyConfig {
        @Config.Comment("Show alloy composition charts.")
        public boolean showAlloys = true;

        @Config.Comment("Radius of the alloy pie chart.")
        @Config.RangeInt(min = 25, max = 50)
        public int pieChartRadius = 32;

        @Config.Comment("Break alloys down into their base elements recursively.")
        public boolean recursive = true;

        @Config.Comment("Show alloy parts by mass instead of by count.")
        public boolean partsByMass = true;
    }

    public static class FunConfig {
        @Config.Comment("Colour benzene rings with the aromantic flag.")
        public boolean aromanticBenzene = false;
    }

    public static class DebugConfig {
        @Config.Comment("Draw each atom's index number, to help when writing molecule files.")
        public boolean debugMode = false;
    }
}
