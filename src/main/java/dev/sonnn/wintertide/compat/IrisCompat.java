package dev.sonnn.wintertide.compat;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * Reflection-based, zero-dependency Iris shaderpack detector.
 * Lets Wintertide automatically soften screen-space tone grading when a shaderpack is active.
 */
public final class IrisCompat {
    private static boolean checked = false;
    private static Object irisApiInstance = null;
    private static Method isShaderPackInUseMethod = null;
    private static boolean lastShaderState = false;
    private static long lastPollMillis = 0L;

    private IrisCompat() {}

    public static boolean isShaderPackInUse() {
        long now = System.currentTimeMillis();
        if (now - lastPollMillis < 1000L) {
            return lastShaderState;
        }
        lastPollMillis = now;

        if (!checked) {
            checked = true;
            if (FabricLoader.getInstance().isModLoaded("iris")) {
                try {
                    Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    Method getInst = apiClass.getMethod("getInstance");
                    irisApiInstance = getInst.invoke(null);
                    isShaderPackInUseMethod = apiClass.getMethod("isShaderPackInUse");
                } catch (Throwable ignored) {
                    irisApiInstance = null;
                }
            }
        }

        if (irisApiInstance != null && isShaderPackInUseMethod != null) {
            try {
                lastShaderState = Boolean.TRUE.equals(isShaderPackInUseMethod.invoke(irisApiInstance));
            } catch (Throwable ignored) {
                lastShaderState = false;
            }
        } else {
            lastShaderState = false;
        }
        return lastShaderState;
    }
}
