package com.moldraw;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import gregtech.api.fluids.GTFluid;
import gregtech.api.unification.material.Material;
import gregtech.api.util.FluidTooltipUtil;

public final class FluidHook {

    private FluidHook() {}

    // GT only appends tooltip suppliers; ours has to go first so state/temperature stay below the drawing.
    // Every material fluid gets one, the drawing itself is looked up lazily (and survives resource reloads).
    @SuppressWarnings("unchecked")
    public static void install() {
        try {
            Field f = FluidTooltipUtil.class.getDeclaredField("tooltips");
            f.setAccessible(true);
            Map<Fluid, List<Supplier<List<String>>>> map = (Map<Fluid, List<Supplier<List<String>>>>) f.get(null);
            int n = 0;
            for (Fluid fluid : FluidRegistry.getRegisteredFluids().values()) {
                if (!(fluid instanceof GTFluid.GTMaterialFluid)) continue;
                Material m = ((GTFluid.GTMaterialFluid) fluid).getMaterial();
                List<Supplier<List<String>>> list = map.get(fluid);
                if (list == null) {
                    FluidTooltipUtil.registerTooltip(fluid, Collections::emptyList);
                    list = map.get(fluid);
                }
                list.add(0, () -> MoleculeLibrary.lines(m));
                n++;
            }
            MolDraw.LOG.info("hooked {} fluid tooltips", n);
        } catch (ReflectiveOperationException | RuntimeException e) {
            MolDraw.LOG.error("could not hook fluid tooltips", e);
        }
    }
}
