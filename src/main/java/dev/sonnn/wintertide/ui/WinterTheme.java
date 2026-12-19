package dev.sonnn.wintertide.ui;

import dev.sonnn.wintertide.config.WintertideConfig;

/**
 * Resolved color palette for the Wintertide web-grade settings UI, HUD, and widgets.
 * Includes the festive New Year / Santa preset (crimson, pine emerald, champagne gold),
 * Aurora Night, Midnight Frost, Obsidian Ice, and Light Frost.
 */
public final class WinterTheme {
    public final int backdropScrim;
    public final int windowBg;
    public final int windowBorder;
    public final int windowTopHighlight;
    public final int glassSheenTop;
    public final int glassSheenBottom;
    public final int sidebarBg;
    public final int contentBg;
    public final int cardBg;
    public final int cardHoverBg;
    public final int cardBorder;
    public final int controlBg;
    public final int controlHoverBg;
    public final int textPrimary;
    public final int textSecondary;
    public final int textMuted;
    public final int accent;
    public final int accentPill;
    public final int accentSoft;
    public final int accentBorder;
    public final int accentText;
    public final int secondaryAccent;
    public final int goldHighlight;
    public final int statusActive;
    public final int statusInactive;
    public final int scrollbarTrack;
    public final int scrollbarThumb;
    public final boolean isLight;
    public final boolean isGlass;
    public final boolean isNewYear;

    private WinterTheme(
            int backdropScrim, int windowBg, int windowBorder, int windowTopHighlight,
            int glassSheenTop, int glassSheenBottom,
            int sidebarBg, int contentBg, int cardBg, int cardHoverBg, int cardBorder,
            int controlBg, int controlHoverBg, int textPrimary, int textSecondary, int textMuted,
            int accent, int accentPill, int accentSoft, int accentBorder, int accentText,
            int secondaryAccent, int goldHighlight,
            int statusActive, int statusInactive, int scrollbarTrack, int scrollbarThumb,
            boolean isLight, boolean isGlass, boolean isNewYear
    ) {
        this.backdropScrim = backdropScrim;
        this.windowBg = windowBg;
        this.windowBorder = windowBorder;
        this.windowTopHighlight = windowTopHighlight;
        this.glassSheenTop = glassSheenTop;
        this.glassSheenBottom = glassSheenBottom;
        this.sidebarBg = sidebarBg;
        this.contentBg = contentBg;
        this.cardBg = cardBg;
        this.cardHoverBg = cardHoverBg;
        this.cardBorder = cardBorder;
        this.controlBg = controlBg;
        this.controlHoverBg = controlHoverBg;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.textMuted = textMuted;
        this.accent = accent;
        this.accentPill = accentPill;
        this.accentSoft = accentSoft;
        this.accentBorder = accentBorder;
        this.accentText = accentText;
        this.secondaryAccent = secondaryAccent;
        this.goldHighlight = goldHighlight;
        this.statusActive = statusActive;
        this.statusInactive = statusInactive;
        this.scrollbarTrack = scrollbarTrack;
        this.scrollbarThumb = scrollbarThumb;
        this.isLight = isLight;
        this.isGlass = isGlass;
        this.isNewYear = isNewYear;
    }

    public static WinterTheme of(WintertideConfig.MenuAppearanceSettings appearance) {
        boolean glass = appearance.glassBlur;
        WintertideConfig.MenuTheme themeType = appearance.theme != null
                ? appearance.theme
                : WintertideConfig.MenuTheme.MIDNIGHT_FROST;

        int acc = appearance.accentColor | 0xFF000000;
        if (themeType == WintertideConfig.MenuTheme.NEW_YEAR_SANTA) {
            // In New Year Santa theme, if user hasn't customized away from default blue, use festive Santa Crimson
            if ((acc & 0x00FFFFFF) == 0x5B7FFF) {
                acc = 0xFFD93848;
            }
        } else if (themeType == WintertideConfig.MenuTheme.AURORA_NIGHT) {
            if ((acc & 0x00FFFFFF) == 0x5B7FFF) {
                acc = 0xFF2AD4A8;
            }
        }

        int accPill = darkenIfTooBright(acc);
        int accSoft = withAlpha(acc, glass ? 0x3A : 0x44);
        int accBorder = withAlpha(acc, glass ? 0xCC : 0xB4);
        int accText = luminance(accPill) > 0.76f ? 0xFF0E1525 : 0xFFFFFFFF;

        return switch (themeType) {
            case NEW_YEAR_SANTA -> new WinterTheme(
                    glass ? 0x3207140F : 0x9007120E,
                    glass ? 0xA80D2119 : 0xFA0E1F18,
                    glass ? 0x6EF5CE78 : 0x48E8C06A,
                    glass ? 0x70FFE5A3 : 0x2CFFE5A3,
                    glass ? 0x24FFD27D : 0x00000000,
                    glass ? 0x08D93848 : 0x00000000,
                    glass ? 0x78091812 : 0xFF0B1913,
                    glass ? 0x6E10271E : 0xFF11241C,
                    glass ? 0x82173428 : 0xFF173026,
                    glass ? 0xA6204535 : 0xFF1F3E31,
                    glass ? 0x42F5CE78 : 0x2EE0BA68,
                    glass ? 0x8C0B1C15 : 0xFF0D1D16,
                    glass ? 0xB8193A2C : 0xFF193529,
                    0xFFFFFAF2,
                    0xFFE2EEDF,
                    0xFFA6C2B2,
                    acc, accPill, accSoft,
                    0xCCF6C96B,
                    0xFFFFFFFF,
                    0xFF2EAE6D, // Pine Emerald green
                    0xFFF6C96B, // Holiday Champagne Gold
                    0xFF3CE083, 0xFF6F8A7B,
                    0x26FFE8B0, 0x7AD93848,
                    false, glass, true
            );
            case AURORA_NIGHT -> new WinterTheme(
                    glass ? 0x2E051118 : 0x8E051017,
                    glass ? 0xA20B1D26 : 0xFA0C1B24,
                    glass ? 0x5C7CF5D8 : 0x385CD9BC,
                    glass ? 0x58B8FFEE : 0x22B8FFEE,
                    glass ? 0x2080FFE4 : 0x00000000,
                    glass ? 0x067B61FF : 0x00000000,
                    glass ? 0x7208151D : 0xFF09151C,
                    glass ? 0x680E222D : 0xFF10212B,
                    glass ? 0x7C152F3D : 0xFF152C38,
                    glass ? 0x9E1E3F52 : 0xFF1D3948,
                    glass ? 0x3A88F5DC : 0x266AD4BC,
                    glass ? 0x880A1922 : 0xFF0C1A22,
                    glass ? 0xB0163342 : 0xFF17303E,
                    0xFFF2FFFC,
                    0xFFC2E8E2,
                    0xFF88B5B0,
                    acc, accPill, accSoft, accBorder, accText,
                    0xFF7B61FF,
                    0xFF6CF7D4,
                    0xFF3EF0C2, 0xFF607D8B,
                    0x24FFFFFF, 0x6E5CE6C8,
                    false, glass, false
            );
            case MIDNIGHT_FROST -> new WinterTheme(
                    glass ? 0x2C060B18 : 0x8E060B16,
                    glass ? 0xA20F182C : 0xFA101728,
                    glass ? 0x5AD2EAFF : 0x34A8CCFF,
                    glass ? 0x5AFFFFFF : 0x20FFFFFF,
                    glass ? 0x1EFFFFFF : 0x00000000,
                    glass ? 0x05A8D4FF : 0x00000000,
                    glass ? 0x740A1120 : 0xFF0C1220,
                    glass ? 0x68111B30 : 0xFF12192B,
                    glass ? 0x7E192642 : 0xFF182238,
                    glass ? 0x9E233458 : 0xFF202D48,
                    glass ? 0x38D4ECFF : 0x24BFDFFF,
                    glass ? 0x880D1528 : 0xFF101829,
                    glass ? 0xB01A2845 : 0xFF1A253E,
                    0xFFF6FAFF,
                    0xFFC8D7F0,
                    0xFF91A4C6,
                    acc, accPill, accSoft, accBorder, accText,
                    0xFF38BDF8,
                    0xFF93C5FD,
                    0xFF4ADE80, 0xFF64748B,
                    0x24FFFFFF, 0x68C8DEFF,
                    false, glass, false
            );
            case OBSIDIAN_ICE -> new WinterTheme(
                    glass ? 0x3005070B : 0x9405070B,
                    glass ? 0xAA12151E : 0xFA12141B,
                    glass ? 0x50E6F0FF : 0x2CE2ECFF,
                    glass ? 0x50FFFFFF : 0x1CFFFFFF,
                    glass ? 0x18FFFFFF : 0x00000000,
                    glass ? 0x04FFFFFF : 0x00000000,
                    glass ? 0x780C0E15 : 0xFF0D0F14,
                    glass ? 0x6E151822 : 0xFF151820,
                    glass ? 0x821E2230 : 0xFF1C202B,
                    glass ? 0xA4282E40 : 0xFF252A38,
                    glass ? 0x34FFFFFF : 0x22FFFFFF,
                    glass ? 0x8E12151E : 0xFF13161E,
                    glass ? 0xB4212635 : 0xFF212632,
                    0xFFF8FAFC,
                    0xFFC0C9D8,
                    0xFF8C96A8,
                    acc, accPill, accSoft, accBorder, accText,
                    0xFF94A3B8,
                    0xFFE2E8F0,
                    0xFF4ADE80, 0xFF6B7280,
                    0x22FFFFFF, 0x5EFFFFFF,
                    false, glass, false
            );
            case LIGHT_FROST -> new WinterTheme(
                    glass ? 0x220D1B2A : 0x6C0D1B2A,
                    glass ? 0xC4F0F7FF : 0xFAEEF5FC,
                    glass ? 0x88FFFFFF : 0x485D86B8,
                    glass ? 0xDDFFFFFF : 0x98FFFFFF,
                    glass ? 0x40FFFFFF : 0x00000000,
                    glass ? 0x0AB8DCFF : 0x00000000,
                    glass ? 0xAAE1EEF9 : 0xFFE2EEF9,
                    glass ? 0xA4F6FAFF : 0xFFF5F9FE,
                    glass ? 0xC8FFFFFF : 0xFFFFFFFF,
                    glass ? 0xE2EDF7FF : 0xFFEEF6FF,
                    glass ? 0x68FFFFFF : 0x34456990,
                    glass ? 0xB8E4EFFA : 0xFFE5EEF8,
                    glass ? 0xD6D7E6F7 : 0xFFD7E5F5,
                    0xFF0E182A,
                    0xFF364B69,
                    0xFF5C7190,
                    acc, accPill, withAlpha(acc, 0x2E), withAlpha(acc, 0xB8), accText,
                    0xFF0284C7,
                    0xFF38BDF8,
                    0xFF16A34A, 0xFF94A3B8,
                    0x200F172A, 0x55334155,
                    true, glass, false
            );
        };
    }

    private static int darkenIfTooBright(int argb) {
        float lum = luminance(argb);
        if (lum <= 0.56f) return argb;
        float factor = Math.max(0.68f, 0.56f / lum);
        int r = Math.round(((argb >>> 16) & 0xFF) * factor);
        int g = Math.round(((argb >>> 8) & 0xFF) * factor);
        int b = Math.round((argb & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }

    public static int lerpColor(int c1, int c2, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static float luminance(int argb) {
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        return 0.299f * r + 0.587f * g + 0.114f * b;
    }
}
