package com.moldraw;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import com.moldraw.render.TooltipImage;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.stack.MaterialStack;

@Mod.EventBusSubscriber(value = Side.CLIENT, modid = Tags.MODID)
public final class TooltipHandler {

    private static final int LINE_HEIGHT = 10;

    private TooltipHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        List<String> tip = event.getToolTip();
        if (tip.isEmpty() || event.getItemStack().isEmpty()) return;
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread()) return;
        MaterialStack ms = OreDictUnifier.getMaterial(event.getItemStack());
        if (ms == null) return;
        List<String> lines = MoleculeLibrary.lines(ms.material);
        if (!lines.isEmpty()) tip.addAll(1, lines);
    }

    // Obscure Tooltips cancels Pre for the tooltips it draws, so PostText only fires for vanilla ones
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onTooltipPre(RenderTooltipEvent.Pre event) {
        MoleculeLines.resetHook();
    }

    @SubscribeEvent
    public static void onPostText(RenderTooltipEvent.PostText event) {
        if (MoleculeLines.drawnByHook() || MoleculeLines.isDisabled()) return;
        try {
            List<String> lines = event.getLines();
            for (int i = 0; i < lines.size(); i++) {
                if (!MoleculeLines.isFirst(lines.get(i))) continue;
                TooltipImage img = MoleculeLines.rendererOf(lines.get(i));
                // vanilla leaves a 2px gap under the title
                if (img != null) img.draw(event.getX(), event.getY() + i * LINE_HEIGHT + (i > 0 ? 2 : 0));
            }
        } catch (Throwable t) {
            MoleculeLines.disable(t);
        }
    }
}
