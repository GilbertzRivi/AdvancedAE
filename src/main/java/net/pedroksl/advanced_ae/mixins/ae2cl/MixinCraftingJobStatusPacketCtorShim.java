package net.pedroksl.advanced_ae.mixins.ae2cl;

import org.spongepowered.asm.mixin.Mixin;

import appeng.core.sync.packets.CraftingJobStatusPacket;

@Mixin(CraftingJobStatusPacket.class)
public abstract class MixinCraftingJobStatusPacketCtorShim {}
