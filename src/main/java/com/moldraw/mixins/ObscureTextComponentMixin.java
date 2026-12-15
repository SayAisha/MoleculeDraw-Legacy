package com.moldraw.mixins;

import net.minecraft.client.gui.FontRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.moldraw.MoleculeLines;

import dev.obscuria.tooltips.client.component.TextComponent;
import dev.obscuria.tooltips.client.render.GuiGraphics;

@Pseudo
@Mixin(targets = "dev.obscuria.tooltips.client.component.TextComponent", remap = false)
public abstract class ObscureTextComponentMixin {

    @Inject(method = "renderText(Lnet/minecraft/client/gui/FontRenderer;IILdev/obscuria/tooltips/client/render/GuiGraphics;)V",
            at = @At("HEAD"), remap = false)
    private void moldraw$drawMolecule(FontRenderer font, int x, int y, GuiGraphics graphics, CallbackInfo ci) {
        MoleculeLines.drawIfPlaceholder(((TextComponent) (Object) this).text(), x, y);
    }
}
