package com.moldraw;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = Tags.MODID,
     name = Tags.MODNAME,
     version = Tags.VERSION,
     clientSideOnly = true,
     guiFactory = "com.moldraw.config.ConfigGuiFactory",
     dependencies = "required-after:gregtech;after:jei",
     acceptedMinecraftVersions = "[1.12.2]")
public class MolDraw {

    public static final Logger LOG = LogManager.getLogger(Tags.MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MoleculeLibrary.init();
    }

    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        FluidHook.install();
        String selfTest = System.getProperty("moldraw.selftest");
        if (selfTest != null) {
            com.moldraw.dev.SelfTest.run(selfTest);
            FMLCommonHandler.instance().exitJava(0, false);
        }
    }
}
