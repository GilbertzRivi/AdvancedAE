package net.pedroksl.advanced_ae.mixins;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModInfo;

public final class AAECompatRuntime {

    private static final Logger LOGGER = LogManager.getLogger("AdvancedAE-Compat");
    private static final boolean VERBOSE =
            Boolean.parseBoolean(System.getProperty("advancedae.compat.verbose", "false"));

    private final Object2ObjectMap<String, String> modMixins;
    private final Set<String> logged = new HashSet<>();

    public AAECompatRuntime(Object2ObjectMap<String, String> modMixins) {
        this.modMixins = modMixins;
    }

    private static final String MIXIN_PACKET_SHIM =
            "net.pedroksl.advanced_ae.mixins.ae2cl.MixinCraftingJobStatusPacketCtorShim";
    private static final String MIXIN_PDH_SHIM = "net.pedroksl.advanced_ae.mixins.ae2cl.MixinPatternDetailsHelperShim";
    private static final String MIXIN_PPI_SHIM = "net.pedroksl.advanced_ae.mixins.ae2cl.MixinProcessingPatternItemShim";
    private static final String MIXIN_EPI_SHIM = "net.pedroksl.advanced_ae.mixins.ae2cl.MixinEncodedPatternItemShim";
    private static final String MIXIN_GUITEXT_SHIM = "net.pedroksl.advanced_ae.mixins.ae2cl.MixinGuiTextShim";

    private static final String MIXIN_CS_AE2 = "net.pedroksl.advanced_ae.mixins.cpu.MixinCraftingServiceAE2";
    private static final String MIXIN_CS_AE2CL = "net.pedroksl.advanced_ae.mixins.cpu.MixinCraftingServiceAE2CL";

    private static final String CRAFTING_SERVICE_INTERNAL = "appeng/me/service/CraftingService";
    private static final String PACKET_INTERNAL = "appeng/core/sync/packets/CraftingJobStatusPacket";
    private static final String PDH_INTERNAL = "appeng/api/crafting/PatternDetailsHelper";
    private static final String PPI_INTERNAL = "appeng/crafting/pattern/ProcessingPatternItem";
    private static final String EPI_INTERNAL = "appeng/crafting/pattern/EncodedPatternItem";
    private static final String GUITEXT_INTERNAL = "appeng/core/localization/GuiText";

    private static final String SUBMITJOB_AE2CL_DESC = "(Lappeng/api/networking/crafting/ICraftingPlan;"
            + "Lappeng/api/networking/crafting/ICraftingRequester;"
            + "Lappeng/api/networking/crafting/ICraftingCPU;"
            + "Z"
            + "Lappeng/api/networking/security/IActionSource;"
            + "Z)"
            + "Lappeng/api/networking/crafting/ICraftingSubmitResult;";

    private static final String CTOR_AE2 =
            "(Ljava/util/UUID;Lappeng/api/stacks/AEKey;JJLappeng/core/sync/packets/CraftingJobStatusPacket$Status;)V";
    private static final String CTOR_AE2CL_6 =
            "(Ljava/util/UUID;Lappeng/api/stacks/AEKey;JJJLappeng/core/sync/packets/CraftingJobStatusPacket$Status;)V";
    private static final String CTOR_AE2CL_7 =
            "(Ljava/util/UUID;Lappeng/api/stacks/AEKey;JJJZLappeng/core/sync/packets/CraftingJobStatusPacket$Status;)V";

    private static final String PDH_NO_AUTHOR = "(Lnet/minecraft/world/item/crafting/CraftingRecipe;"
            + "[Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemStack;ZZ)"
            + "Lnet/minecraft/world/item/ItemStack;";
    private static final String PDH_WITH_AUTHOR = "(Lnet/minecraft/world/item/crafting/CraftingRecipe;"
            + "[Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemStack;ZZLjava/lang/String;)"
            + "Lnet/minecraft/world/item/ItemStack;";

    private static final String PPI_ENCODE_NO_AUTHOR =
            "([Lappeng/api/stacks/GenericStack;[Lappeng/api/stacks/GenericStack;)"
                    + "Lnet/minecraft/world/item/ItemStack;";
    private static final String PPI_ENCODE_WITH_AUTHOR =
            "([Lappeng/api/stacks/GenericStack;[Lappeng/api/stacks/GenericStack;Ljava/lang/String;)"
                    + "Lnet/minecraft/world/item/ItemStack;";

    private static final String EPI_GET_STACK_COMPONENT_WITH_BOOL =
            "(Lappeng/api/stacks/GenericStack;Z)Lnet/minecraft/network/chat/Component;";
    private static final String EPI_GET_STACK_COMPONENT_NO_BOOL =
            "(Lappeng/api/stacks/GenericStack;)Lnet/minecraft/network/chat/Component;";

    private static final String GUITEXT_ENUM_DESC = "L" + GUITEXT_INTERNAL + ";";
    private static final String GUITEXT_VALUES_ARRAY_DESC = "[L" + GUITEXT_INTERNAL + ";";
    private static final String GUITEXT_CTOR_3 = "(Ljava/lang/String;ILjava/lang/String;)V";
    private static final String GUITEXT_CTOR_4 = "(Ljava/lang/String;ILjava/lang/String;Ljava/lang/String;)V";

    private boolean isAe2clSubmitJob = false;

    private boolean needsPacketCtorShim = false;
    private boolean needsPdhOverloadShim = false;
    private boolean needsPpiOverloadShim = false;
    private boolean needsEpiOverloadShim = false;
    private boolean needsGuiTextWith = false;

    public void onLoad(String mixinPackage) {
        if (VERBOSE) LOGGER.info("[AAECompat] onLoad: {}", mixinPackage);

        ClassNode cs = readClassNode(CRAFTING_SERVICE_INTERNAL + ".class");
        this.isAe2clSubmitJob =
                (cs != null && hasMethod(cs, "submitJob", SUBMITJOB_AE2CL_DESC)) || isModLoaded("ae2cl");

        ClassNode packet = readClassNode(PACKET_INTERNAL + ".class");
        if (packet != null) {
            boolean hasAe2 = hasMethod(packet, "<init>", CTOR_AE2);
            boolean has6 = hasMethod(packet, "<init>", CTOR_AE2CL_6);
            boolean has7 = hasMethod(packet, "<init>", CTOR_AE2CL_7);
            this.needsPacketCtorShim = (!hasAe2) && (has6 || has7);
        } else this.needsPacketCtorShim = isModLoaded("ae2cl");

        ClassNode pdh = readClassNode(PDH_INTERNAL + ".class");
        if (pdh != null) {
            this.needsPdhOverloadShim = hasMethod(pdh, "encodeCraftingPattern", PDH_WITH_AUTHOR)
                    && !hasMethod(pdh, "encodeCraftingPattern", PDH_NO_AUTHOR);
        } else this.needsPdhOverloadShim = isModLoaded("ae2cl");

        ClassNode ppi = readClassNode(PPI_INTERNAL + ".class");
        if (ppi != null) {
            this.needsPpiOverloadShim =
                    hasMethod(ppi, "encode", PPI_ENCODE_WITH_AUTHOR) && !hasMethod(ppi, "encode", PPI_ENCODE_NO_AUTHOR);
        } else this.needsPpiOverloadShim = isModLoaded("ae2cl");

        ClassNode epi = readClassNode(EPI_INTERNAL + ".class");
        if (epi != null) {
            this.needsEpiOverloadShim = hasMethod(epi, "getStackComponent", EPI_GET_STACK_COMPONENT_WITH_BOOL)
                    && !hasMethod(epi, "getStackComponent", EPI_GET_STACK_COMPONENT_NO_BOOL);
        } else this.needsEpiOverloadShim = isModLoaded("ae2cl");

        ClassNode gt = readClassNode(GUITEXT_INTERNAL + ".class");
        if (gt != null) {
            this.needsGuiTextWith =
                    !hasField(gt, "With", GUITEXT_ENUM_DESC) && findEnumValuesArrayFieldName(gt) != null;
        } else this.needsGuiTextWith = isModLoaded("ae2cl");

        if (VERBOSE) {
            LOGGER.info("[AAECompat] Detected: isAe2clSubmitJob={}", isAe2clSubmitJob);
            LOGGER.info(
                    "[AAECompat] Shims: packetCtor={}, pdhNoAuthor={}, ppiNoAuthor={}, epiNoBool={}, guiTextWith={}",
                    needsPacketCtorShim,
                    needsPdhOverloadShim,
                    needsPpiOverloadShim,
                    needsEpiOverloadShim,
                    needsGuiTextWith);
        }
    }

    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (modMixins.containsKey(mixinClassName)) {
            return isModLoaded(modMixins.get(mixinClassName));
        }

        if (MIXIN_CS_AE2.equals(mixinClassName)) return !isAe2clSubmitJob;
        if (MIXIN_CS_AE2CL.equals(mixinClassName)) return isAe2clSubmitJob;

        if (MIXIN_PACKET_SHIM.equals(mixinClassName)) return needsPacketCtorShim;
        if (MIXIN_PDH_SHIM.equals(mixinClassName)) return needsPdhOverloadShim;
        if (MIXIN_PPI_SHIM.equals(mixinClassName)) return needsPpiOverloadShim;
        if (MIXIN_EPI_SHIM.equals(mixinClassName)) return needsEpiOverloadShim;
        if (MIXIN_GUITEXT_SHIM.equals(mixinClassName)) return needsGuiTextWith;

        return true;
    }

    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        String targetInternal = targetClassName.replace('.', '/');

        if (needsPacketCtorShim && PACKET_INTERNAL.equals(targetInternal)) ensurePacketAe2CtorExists(targetClass);
        if (needsPdhOverloadShim && PDH_INTERNAL.equals(targetInternal)) ensurePdhNoAuthorOverloadExists(targetClass);
        if (needsPpiOverloadShim && PPI_INTERNAL.equals(targetInternal)) ensurePpiNoAuthorOverloadExists(targetClass);
        if (needsEpiOverloadShim && EPI_INTERNAL.equals(targetInternal)) ensureEpiNoBoolOverloadExists(targetClass);
        if (needsGuiTextWith && GUITEXT_INTERNAL.equals(targetInternal))
            ensureGuiTextWithEnumConstantExists(targetClass);

        if (VERBOSE) {
            String key = "patched:" + targetInternal;
            if (logged.add(key)) LOGGER.info("[AAECompat] patched target {}", targetClassName);
        }
    }

    private static void ensurePacketAe2CtorExists(ClassNode cn) {
        if (hasMethod(cn, "<init>", CTOR_AE2)) return;

        boolean has6 = hasMethod(cn, "<init>", CTOR_AE2CL_6);
        boolean has7 = hasMethod(cn, "<init>", CTOR_AE2CL_7);
        if (!has6 && !has7) return;

        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", CTOR_AE2, null, null);
        InsnList insn = m.instructions;

        insn.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 1));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 2));
        insn.add(new VarInsnNode(Opcodes.LLOAD, 3));
        insn.add(new VarInsnNode(Opcodes.LLOAD, 5));
        insn.add(new InsnNode(Opcodes.LCONST_0));

        if (has6) {
            insn.add(new VarInsnNode(Opcodes.ALOAD, 7));
            insn.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, PACKET_INTERNAL, "<init>", CTOR_AE2CL_6, false));
            insn.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 8;
            m.maxLocals = 8;
        } else {
            insn.add(new InsnNode(Opcodes.ICONST_0));
            insn.add(new VarInsnNode(Opcodes.ALOAD, 7));
            insn.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, PACKET_INTERNAL, "<init>", CTOR_AE2CL_7, false));
            insn.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 9;
            m.maxLocals = 8;
        }

        cn.methods.add(m);
    }

    private static void ensurePdhNoAuthorOverloadExists(ClassNode cn) {
        if (hasMethod(cn, "encodeCraftingPattern", PDH_NO_AUTHOR)) return;
        if (!hasMethod(cn, "encodeCraftingPattern", PDH_WITH_AUTHOR)) return;

        MethodNode m = new MethodNode(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "encodeCraftingPattern", PDH_NO_AUTHOR, null, null);

        InsnList insn = m.instructions;
        insn.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 1));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 2));
        insn.add(new VarInsnNode(Opcodes.ILOAD, 3));
        insn.add(new VarInsnNode(Opcodes.ILOAD, 4));
        insn.add(new LdcInsnNode(""));

        insn.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC, PDH_INTERNAL, "encodeCraftingPattern", PDH_WITH_AUTHOR, false));
        insn.add(new InsnNode(Opcodes.ARETURN));

        m.maxStack = 6;
        m.maxLocals = 5;
        cn.methods.add(m);
    }

    private static void ensurePpiNoAuthorOverloadExists(ClassNode cn) {
        if (hasMethod(cn, "encode", PPI_ENCODE_NO_AUTHOR)) return;
        if (!hasMethod(cn, "encode", PPI_ENCODE_WITH_AUTHOR)) return;

        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "encode", PPI_ENCODE_NO_AUTHOR, null, null);
        InsnList insn = m.instructions;

        insn.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 1));
        insn.add(new VarInsnNode(Opcodes.ALOAD, 2));
        insn.add(new LdcInsnNode(""));

        insn.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, PPI_INTERNAL, "encode", PPI_ENCODE_WITH_AUTHOR, false));
        insn.add(new InsnNode(Opcodes.ARETURN));

        m.maxStack = 4;
        m.maxLocals = 3;
        cn.methods.add(m);
    }

    private static void ensureEpiNoBoolOverloadExists(ClassNode cn) {
        if (hasMethod(cn, "getStackComponent", EPI_GET_STACK_COMPONENT_NO_BOOL)) return;
        if (!hasMethod(cn, "getStackComponent", EPI_GET_STACK_COMPONENT_WITH_BOOL)) return;

        MethodNode m = new MethodNode(
                Opcodes.ACC_PROTECTED | Opcodes.ACC_STATIC,
                "getStackComponent",
                EPI_GET_STACK_COMPONENT_NO_BOOL,
                null,
                null);

        InsnList insn = m.instructions;
        insn.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insn.add(new InsnNode(Opcodes.ICONST_0));
        insn.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC, EPI_INTERNAL, "getStackComponent", EPI_GET_STACK_COMPONENT_WITH_BOOL, false));
        insn.add(new InsnNode(Opcodes.ARETURN));

        m.maxStack = 2;
        m.maxLocals = 1;
        cn.methods.add(m);
    }

    private static void ensureGuiTextWithEnumConstantExists(ClassNode cn) {
        if (hasField(cn, "With", GUITEXT_ENUM_DESC)) return;

        String valuesField = findEnumValuesArrayFieldName(cn);
        if (valuesField == null) return;

        String ctorDesc = null;
        if (hasMethod(cn, "<init>", GUITEXT_CTOR_3)) ctorDesc = GUITEXT_CTOR_3;
        else if (hasMethod(cn, "<init>", GUITEXT_CTOR_4)) ctorDesc = GUITEXT_CTOR_4;
        else return;

        cn.fields.add(new FieldNode(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM,
                "With",
                GUITEXT_ENUM_DESC,
                null,
                null));

        MethodNode clinit = null;
        for (MethodNode m : cn.methods) {
            if ("<clinit>".equals(m.name)) {
                clinit = m;
                break;
            }
        }
        if (clinit == null) return;

        AbstractInsnNode ret = null;
        for (AbstractInsnNode insn = clinit.instructions.getLast(); insn != null; insn = insn.getPrevious()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                ret = insn;
                break;
            }
        }
        if (ret == null) return;

        int ordLocal = clinit.maxLocals;
        int oldArrLocal = ordLocal + 1;
        int newArrLocal = ordLocal + 2;
        clinit.maxLocals += 3;

        InsnList patch = new InsnList();

        patch.add(new FieldInsnNode(Opcodes.GETSTATIC, GUITEXT_INTERNAL, valuesField, GUITEXT_VALUES_ARRAY_DESC));
        patch.add(new VarInsnNode(Opcodes.ASTORE, oldArrLocal));

        patch.add(new VarInsnNode(Opcodes.ALOAD, oldArrLocal));
        patch.add(new InsnNode(Opcodes.ARRAYLENGTH));
        patch.add(new VarInsnNode(Opcodes.ISTORE, ordLocal));

        patch.add(new TypeInsnNode(Opcodes.NEW, GUITEXT_INTERNAL));
        patch.add(new InsnNode(Opcodes.DUP));
        patch.add(new LdcInsnNode("With"));
        patch.add(new VarInsnNode(Opcodes.ILOAD, ordLocal));
        patch.add(new LdcInsnNode("with"));
        if (GUITEXT_CTOR_4.equals(ctorDesc)) {
            patch.add(new LdcInsnNode("gui.advanced_ae"));
        }
        patch.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, GUITEXT_INTERNAL, "<init>", ctorDesc, false));
        patch.add(new FieldInsnNode(Opcodes.PUTSTATIC, GUITEXT_INTERNAL, "With", GUITEXT_ENUM_DESC));

        patch.add(new VarInsnNode(Opcodes.ILOAD, ordLocal));
        patch.add(new InsnNode(Opcodes.ICONST_1));
        patch.add(new InsnNode(Opcodes.IADD));
        patch.add(new TypeInsnNode(Opcodes.ANEWARRAY, GUITEXT_INTERNAL));
        patch.add(new VarInsnNode(Opcodes.ASTORE, newArrLocal));

        patch.add(new VarInsnNode(Opcodes.ALOAD, oldArrLocal));
        patch.add(new InsnNode(Opcodes.ICONST_0));
        patch.add(new VarInsnNode(Opcodes.ALOAD, newArrLocal));
        patch.add(new InsnNode(Opcodes.ICONST_0));
        patch.add(new VarInsnNode(Opcodes.ILOAD, ordLocal));
        patch.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                "java/lang/System",
                "arraycopy",
                "(Ljava/lang/Object;ILjava/lang/Object;II)V",
                false));

        patch.add(new VarInsnNode(Opcodes.ALOAD, newArrLocal));
        patch.add(new VarInsnNode(Opcodes.ILOAD, ordLocal));
        patch.add(new FieldInsnNode(Opcodes.GETSTATIC, GUITEXT_INTERNAL, "With", GUITEXT_ENUM_DESC));
        patch.add(new InsnNode(Opcodes.AASTORE));

        patch.add(new VarInsnNode(Opcodes.ALOAD, newArrLocal));
        patch.add(new FieldInsnNode(Opcodes.PUTSTATIC, GUITEXT_INTERNAL, valuesField, GUITEXT_VALUES_ARRAY_DESC));

        clinit.maxStack = Math.max(clinit.maxStack, 8);
        clinit.instructions.insertBefore(ret, patch);
    }

    private static String findEnumValuesArrayFieldName(ClassNode cn) {
        for (FieldNode f : cn.fields) {
            if (GUITEXT_VALUES_ARRAY_DESC.equals(f.desc) && (f.access & Opcodes.ACC_STATIC) != 0) {
                if ((f.access & Opcodes.ACC_SYNTHETIC) != 0) return f.name;
            }
        }
        for (FieldNode f : cn.fields) {
            if (GUITEXT_VALUES_ARRAY_DESC.equals(f.desc) && (f.access & Opcodes.ACC_STATIC) != 0) {
                return f.name;
            }
        }
        return null;
    }

    private static ClassNode readClassNode(String classResourcePath) {
        try (InputStream in = AAECompatRuntime.class.getClassLoader().getResourceAsStream(classResourcePath)) {
            if (in == null) return null;
            ClassReader cr = new ClassReader(in);
            ClassNode cn = new ClassNode();
            cr.accept(cn, 0);
            return cn;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean hasMethod(ClassNode cn, String name, String desc) {
        for (MethodNode m : cn.methods) {
            if (name.equals(m.name) && desc.equals(m.desc)) return true;
        }
        return false;
    }

    private static boolean hasField(ClassNode cn, String name, String desc) {
        for (FieldNode f : cn.fields) {
            if (name.equals(f.name) && desc.equals(f.desc)) return true;
        }
        return false;
    }

    private static boolean isModLoaded(String modId) {
        try {
            if (ModList.get() == null) {
                return LoadingModList.get().getMods().stream()
                        .map(ModInfo::getModId)
                        .anyMatch(modId::equals);
            } else {
                return ModList.get().isLoaded(modId);
            }
        } catch (Throwable t) {
            return false;
        }
    }
}
