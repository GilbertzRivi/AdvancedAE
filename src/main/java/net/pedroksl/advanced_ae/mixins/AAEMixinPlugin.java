package net.pedroksl.advanced_ae.mixins;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

public final class AAEMixinPlugin implements IMixinConfigPlugin {

    private static final Object2ObjectMap<String, String> MOD_MIXINS = new Object2ObjectOpenHashMap<>(
            new String[] {
                "net.pedroksl.advanced_ae.mixins.appflux.MixinAdvPatternProviderMenu",
                "net.pedroksl.advanced_ae.mixins.appflux.MixinAdvPatternProviderScreen",
                "net.pedroksl.advanced_ae.mixins.appflux.MixinSmallAdvPatternProviderScreen",
                "net.pedroksl.advanced_ae.mixins.appflux.MixinAdvPatternProviderLogic",
                "net.pedroksl.advanced_ae.mixins.appflux.MixinAdvPatternProviderLogicHost",
                "net.pedroksl.advanced_ae.mixins.eae.MixinContainerPatternModifier",
            },
            new String[] {"appflux", "appflux", "appflux", "appflux", "appflux", "expatternprovider"},
            Object2ObjectOpenHashMap.DEFAULT_LOAD_FACTOR);

    private final AAECompatRuntime runtime = new AAECompatRuntime(MOD_MIXINS);

    @Override
    public void onLoad(String mixinPackage) {
        runtime.onLoad(mixinPackage);
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return runtime.shouldApplyMixin(targetClassName, mixinClassName);
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        runtime.postApply(targetClassName, targetClass, mixinClassName, mixinInfo);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
