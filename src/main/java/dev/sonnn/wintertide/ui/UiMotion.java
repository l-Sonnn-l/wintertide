package dev.sonnn.wintertide.ui;

import java.util.HashMap;
import java.util.Map;

/**
 * Frame-rate-independent exponential easing (half-life in seconds) for silky Apple/Aether-style UI animations.
 */
public final class UiMotion {
    private float value;
    private final float halfLife;

    public UiMotion(float initial, float halfLife) {
        this.value = initial;
        this.halfLife = Math.max(0.005f, halfLife);
    }

    public float value() {
        return value;
    }

    public void snap(float next) {
        this.value = next;
    }

    public float advance(float target, float dt, boolean animate) {
        if (!animate) {
            value = target;
            return value;
        }
        if (Math.abs(target - value) < 0.001f) {
            value = target;
            return value;
        }
        double k = Math.pow(0.5, Math.max(0.0, dt) / halfLife);
        value = (float) (target + (value - target) * k);
        if (Math.abs(target - value) < 0.001f) {
            value = target;
        }
        return value;
    }

    /**
     * Lightweight keyed animation bank for smooth hover, toggle, and button transitions.
     */
    public static final class Bank {
        private final Map<String, UiMotion> map = new HashMap<>();
        private boolean anyMoved = false;

        public void beginFrame() {
            anyMoved = false;
        }

        public boolean didAnyMove() {
            return anyMoved;
        }

        public float step(String key, float target, float halfLife, float dt, boolean animate) {
            UiMotion m = map.get(key);
            if (m == null) {
                m = new UiMotion(target, halfLife);
                map.put(key, m);
                return target;
            }
            float before = m.value();
            float after = m.advance(target, dt, animate);
            if (Math.abs(after - before) > 0.0005f || Math.abs(target - after) > 0.001f) {
                anyMoved = true;
            }
            return after;
        }

        public boolean hasPendingTarget(String key, float target) {
            UiMotion m = map.get(key);
            return m != null && Math.abs(target - m.value()) > 0.001f;
        }

        public void clear() {
            map.clear();
            anyMoved = false;
        }
    }
}
