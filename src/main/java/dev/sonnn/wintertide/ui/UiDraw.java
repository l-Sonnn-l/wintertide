package dev.sonnn.wintertide.ui;

import dev.sonnn.wintertide.config.ConfigManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * Smooth, anti-aliased 2D UI primitives with 3-tier web typography (Title, Medium, Body).
 */
public final class UiDraw {
    public static final Style STYLE_BODY = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("wintertide", "ui")));
    public static final Style STYLE_MEDIUM = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("wintertide", "ui_medium")));
    public static final Style STYLE_TITLE = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("wintertide", "ui_title")));

    private UiDraw() {}

    public static Style bodyStyle() {
        return ConfigManager.get().menu.useModernFont ? STYLE_BODY : Style.EMPTY;
    }

    public static Style mediumStyle() {
        return ConfigManager.get().menu.useModernFont ? STYLE_MEDIUM : Style.EMPTY;
    }

    public static Style titleStyle() {
        return ConfigManager.get().menu.useModernFont ? STYLE_TITLE : Style.EMPTY.withBold(true);
    }

    public static MutableComponent styled(String literal, Style style) {
        return Component.literal(literal).withStyle(style);
    }

    public static void drawTitle(GuiGraphicsExtractor g, Font font, String literal, int x, int y, int color) {
        g.text(font, styled(literal, titleStyle()), x, y, color, false);
    }

    public static void drawMedium(GuiGraphicsExtractor g, Font font, String literal, int x, int y, int color) {
        g.text(font, styled(literal, mediumStyle()), x, y, color, false);
    }

    public static void drawBody(GuiGraphicsExtractor g, Font font, String literal, int x, int y, int color) {
        g.text(font, styled(literal, bodyStyle()), x, y, color, false);
    }

    public static void drawCenteredMedium(GuiGraphicsExtractor g, Font font, String literal, int cx, int y, int color) {
        Component comp = styled(literal, mediumStyle());
        g.text(font, comp, cx - font.width(comp) / 2, y, color, false);
    }

    public static void drawCenteredTitle(GuiGraphicsExtractor g, Font font, String literal, int cx, int y, int color) {
        Component comp = styled(literal, titleStyle());
        g.text(font, comp, cx - font.width(comp) / 2, y, color, false);
    }

    public static void drawCenteredBody(GuiGraphicsExtractor g, Font font, String literal, int cx, int y, int color) {
        Component comp = styled(literal, bodyStyle());
        g.text(font, comp, cx - font.width(comp) / 2, y, color, false);
    }

    public static int width(Font font, String literal, Style style) {
        return font.width(styled(literal, style));
    }

    public static String trimToWidth(Font font, String literal, int maxW, Style style) {
        if (width(font, literal, style) <= maxW) return literal;
        String ellipsis = "…";
        int ellW = width(font, ellipsis, style);
        int target = Math.max(8, maxW - ellW);
        int lo = 0, hi = literal.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (width(font, literal.substring(0, mid), style) <= target) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return literal.substring(0, lo) + ellipsis;
    }

    /**
     * Draws a silky-smooth anti-aliased rounded rectangle using a 9-slice SDF texture.
     */
    public static void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        UiTextures.ensureInitialized();
        int r = Math.min(radius, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        drawNineSlice(g, UiTextures.ROUNDED_FILL, x, y, w, h, r, color);
    }

    /**
     * Draws a crisp anti-aliased rounded border using a 9-slice SDF border texture.
     */
    public static void drawRoundedBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 2 || h <= 2 || (color >>> 24) == 0) return;
        UiTextures.ensureInitialized();
        int r = Math.min(radius, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fill(x, y, x + w, y + 1, color);
            g.fill(x, y + h - 1, x + w, y + h, color);
            g.fill(x, y + 1, x + 1, y + h - 1, color);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
            return;
        }
        drawNineSlice(g, UiTextures.ROUNDED_BORDER, x, y, w, h, r, color);
    }

    private static void drawNineSlice(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int r, int color) {
        int s = UiTextures.TEX_SIZE;
        int c = UiTextures.CORNER_UV;
        int midUV = s - c * 2;
        int midW = w - r * 2;
        int midH = h - r * 2;

        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, r, r, c, c, s, s, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - r, y, s - c, 0, r, r, c, c, s, s, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h - r, 0, s - c, r, r, c, c, s, s, color);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - r, y + h - r, s - c, s - c, r, r, c, c, s, s, color);

        if (midW > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + r, y, c, 0, midW, r, midUV, c, s, s, color);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + r, y + h - r, c, s - c, midW, r, midUV, c, s, s, color);
        }
        if (midH > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + r, 0, c, r, midH, c, midUV, s, s, color);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - r, y + r, s - c, c, r, midH, c, midUV, s, s, color);
        }
        if (midW > 0 && midH > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + r, y + r, c, c, midW, midH, midUV, midUV, s, s, color);
        }
    }

    public static void drawGlassPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius,
                                      int fillColor, int borderColor, int topHighlight) {
        fillRoundedRect(g, x, y, w, h, radius, fillColor);
        if ((topHighlight >>> 24) != 0 && w > radius * 2 + 2) {
            g.fill(x + radius, y + 1, x + w - radius, y + 2, topHighlight);
        }
        drawRoundedBorder(g, x, y, w, h, radius, borderColor);
    }

    public static void fillCircle(GuiGraphicsExtractor g, int x, int y, int diameter, int color) {
        if (diameter <= 0 || (color >>> 24) == 0) return;
        UiTextures.ensureInitialized();
        g.blit(RenderPipelines.GUI_TEXTURED, UiTextures.CIRCLE, x, y, 0, 0,
                diameter, diameter, UiTextures.TEX_SIZE, UiTextures.TEX_SIZE,
                UiTextures.TEX_SIZE, UiTextures.TEX_SIZE, color);
    }

    public static void drawSoftGlow(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        UiTextures.ensureInitialized();
        g.blit(RenderPipelines.GUI_TEXTURED, UiTextures.SOFT_GLOW, x, y, 0, 0,
                w, h, UiTextures.TEX_SIZE, UiTextures.TEX_SIZE,
                UiTextures.TEX_SIZE, UiTextures.TEX_SIZE, color);
    }

    public static void drawToggleSwitch(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                        float progress, int offBg, int onBg, int borderColor) {
        int trackColor = WinterTheme.lerpColor(offBg, onBg, progress);
        int radius = h / 2;
        fillRoundedRect(g, x, y, w, h, radius, trackColor);
        drawRoundedBorder(g, x, y, w, h, radius, borderColor);

        int knobSize = h - 4;
        int knobMinX = x + 2;
        int knobMaxX = x + w - knobSize - 2;
        int knobX = Math.round(knobMinX + (knobMaxX - knobMinX) * progress);
        int knobY = y + 2;
        fillCircle(g, knobX, knobY + 1, knobSize, 0x38000000);
        fillCircle(g, knobX, knobY, knobSize, 0xFFFFFFFF);
    }

    public static void drawSlider(GuiGraphicsExtractor g, int x, int y, int w, float normValue,
                                  int trackBg, int fillLeft, int fillRight, boolean hovered) {
        normValue = Math.max(0.0f, Math.min(1.0f, normValue));
        int trackH = 5;
        int trackY = y + 5;
        fillRoundedRect(g, x, trackY, w, trackH, 2, trackBg);

        int fillW = Math.max(5, Math.round(w * normValue));
        if (fillLeft == fillRight) {
            fillRoundedRect(g, x, trackY, fillW, trackH, 2, fillLeft);
        } else {
            int steps = Math.min(28, Math.max(6, w / 6));
            for (int i = 0; i < steps; i++) {
                int sx1 = x + (w * i) / steps;
                int sx2 = x + (w * (i + 1)) / steps;
                float t = (i + 0.5f) / steps;
                int c = WinterTheme.lerpColor(fillLeft, fillRight, t);
                g.fill(sx1, trackY, sx2, trackY + trackH, c);
            }
        }

        int thumbD = hovered ? 13 : 11;
        int thumbCenterX = x + Math.round(w * normValue);
        int thumbCenterY = trackY + trackH / 2;
        if (hovered) {
            drawSoftGlow(g, thumbCenterX - 11, thumbCenterY - 11, 22, 22, WinterTheme.withAlpha(fillLeft, 0x77));
        }
        fillCircle(g, thumbCenterX - thumbD / 2, thumbCenterY - thumbD / 2 + 1, thumbD, 0x40000000);
        fillCircle(g, thumbCenterX - thumbD / 2, thumbCenterY - thumbD / 2, thumbD, 0xFFFFFFFF);
    }

    public static void drawDot(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        drawSoftGlow(g, cx - r * 2, cy - r * 2, r * 4, r * 4, WinterTheme.withAlpha(color, 0x88));
        fillCircle(g, cx - r, cy - r, r * 2, color);
    }

    public static void drawCrystalIcon(GuiGraphicsExtractor g, int cx, int cy, int size, int accent) {
        UiTextures.ensureInitialized();
        drawSoftGlow(g, cx - size, cy - size, size * 2, size * 2, WinterTheme.withAlpha(accent, 0x55));
        int x = cx - size / 2;
        int y = cy - size / 2;
        g.blit(RenderPipelines.GUI_TEXTURED, UiTextures.CRYSTAL, x, y, 0, 0,
                size, size, UiTextures.TEX_SIZE, UiTextures.TEX_SIZE,
                UiTextures.TEX_SIZE, UiTextures.TEX_SIZE, accent);
    }
}
