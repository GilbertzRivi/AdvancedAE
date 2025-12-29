package net.pedroksl.advanced_ae.mixins.ae2cl;

import org.spongepowered.asm.mixin.Mixin;

import appeng.core.localization.GuiText;

@Mixin(GuiText.class)
public abstract class MixinGuiTextShim {}
