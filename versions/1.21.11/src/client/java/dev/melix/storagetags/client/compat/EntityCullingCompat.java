package dev.melix.storagetags.client.compat;

import net.minecraft.block.entity.BlockEntity;

import java.lang.reflect.Method;

public final class EntityCullingCompat {
    private static final String[] CULLABLE_CLASSES = {
            "dev.tr7zw.entityculling.access.Cullable",
            "dev.tr7zw.entityculling.versionless.access.Cullable"
    };

    private static final Class<?> CULLABLE_CLASS;
    private static final Method IS_CULLED_METHOD;

    static {
        Class<?> foundClass = null;
        Method foundMethod = null;
        for (String name : CULLABLE_CLASSES) {
            try {
                Class<?> cls = Class.forName(name);
                Method m = cls.getMethod("isCulled");
                if (m.getReturnType() == boolean.class) {
                    foundClass = cls;
                    foundMethod = m;
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        CULLABLE_CLASS = foundClass;
        IS_CULLED_METHOD = foundMethod;
    }

    private EntityCullingCompat() {
    }

    public static boolean isAvailable() {
        return CULLABLE_CLASS != null && IS_CULLED_METHOD != null;
    }

    public static boolean isCulled(BlockEntity blockEntity) {
        if (CULLABLE_CLASS == null || IS_CULLED_METHOD == null || blockEntity == null) {
            return false;
        }
        if (!CULLABLE_CLASS.isInstance(blockEntity)) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(IS_CULLED_METHOD.invoke(blockEntity));
        } catch (Throwable ignored) {
            return false;
        }
    }
}
