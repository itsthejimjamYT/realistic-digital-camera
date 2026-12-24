package com.itsthejimjam.realcamera.client;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.6 && <26.4
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Photo mode's own drawing layer, so the menu looks the same as the Zelda photo mode
 * whatever Minecraft's GUI scale is: a 540-unit-high canvas (one unit = window height /
 * 540 pixels x UI Size, as in the Zelda menu) and the Windows UI font (Segoe UI, read from
 * the PC at start, baked 40 px high and drawn scaled; Tahoma / Arial / Java's sans-serif
 * if it is missing). Sizes and colours: docs/zelda-ui-spec.md section 4.
 */
public final class Ui {
	private Ui() {
	}

	/** The mod's font height in units; text is drawn at FONT x 1.25. */
	public static final float FONT = 9.0f;
	public static final float TEXT = FONT * 1.25f;
	public static final String[] UI_SIZE_OPTIONS = {"Small", "Medium", "Large"};
	private static final float[] UI_SIZE = {0.75f, 1.0f, 1.3f};
	private static int uiSize = 1;

	/** Window pixels per unit. */
	private static float g = 2.0f;
	/** Minecraft GUI units per unit. */
	private static float k = 1.0f;
	private static float vw = 960.0f;
	private static float vh = 540.0f;

	public static int uiSizeIndex() {
		return uiSize;
	}

	public static void setUiSizeIndex(int i) {
		uiSize = Math.max(0, Math.min(UI_SIZE.length - 1, i));
	}

	public static void measure() {
		var win = Minecraft.getInstance().getWindow();
		g = Math.max(0.75f, win.getHeight() / 540.0f * UI_SIZE[uiSize]);
		k = g / (float) win.getGuiScale();
		vw = win.getWidth() / g;
		vh = win.getHeight() / g;
	}

	/** Start drawing in units; every begin needs an {@link #end}. */
	public static void begin(GuiGraphicsExtractor gr) {
		measure();
		push(gr);
		scale(gr, k, k);
	}

	public static void end(GuiGraphicsExtractor gr) {
		pop(gr);
	}

	public static float w() {
		return vw;
	}

	public static float h() {
		return vh;
	}

	public static float px() {
		return 1.0f / g;   // one window pixel, in units
	}

	/** Clip to a rectangle given in units. Before 1.21.4 the game's scissor takes GUI coordinates and ignores the transform
	 *  that {@link #begin} sets, so the rectangle is converted (James 2026-12-18: the Editor's tone curve, cut by the
	 *  window's bottom edge, was not drawn until it was scrolled fully into view). 1.21.4's enableScissor applies the
	 *  transform itself (transformAxisAligned): converting there too cut the curve away again. */
	public static void scissor(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1) {
		//? if >=1.21.4 {
		gr.enableScissor((int) Math.floor(x0), (int) Math.floor(y0), (int) Math.ceil(x1), (int) Math.ceil(y1));
		//?} else
		/*gr.enableScissor((int) Math.floor(x0 * k), (int) Math.floor(y0 * k), (int) Math.ceil(x1 * k), (int) Math.ceil(y1 * k));*/
	}

	/** Minecraft GUI coordinate -> units. */
	public static float fromGui(double v) {
		return (float) (v / k);
	}

	public static float toGui(float v) {
		return v * k;
	}

	// ------------------------------------------------------------------ the GUI's transform (2D since 1.21.6, a PoseStack before)

	public static void push(GuiGraphicsExtractor gr) {
		//? if >=1.21.6 {
		gr.pose().pushMatrix();
		//?} else
		/*gr.pose().pushPose();*/
	}

	public static void pop(GuiGraphicsExtractor gr) {
		//? if >=1.21.6 {
		gr.pose().popMatrix();
		//?} else
		/*gr.pose().popPose();*/
	}

	public static void translate(GuiGraphicsExtractor gr, float x, float y) {
		//? if >=1.21.6 {
		gr.pose().translate(x, y);
		//?} else
		/*gr.pose().translate(x, y, 0.0f);*/
	}

	public static void scale(GuiGraphicsExtractor gr, float x, float y) {
		//? if >=1.21.6 {
		gr.pose().scale(x, y);
		//?} else
		/*gr.pose().scale(x, y, 1.0f);*/
	}

	public static void rotate(GuiGraphicsExtractor gr, float radians) {
		//? if >=1.21.6 {
		gr.pose().rotate(radians);
		//?} else if >=1.19.3 {
		/*gr.pose().mulPose(com.mojang.math.Axis.ZP.rotation(radians));
		*///?} else
		/*gr.pose().mulPose(com.mojang.math.Vector3f.ZP.rotation(radians));*/
	}

	/** Part u, v, w x h of a texture (texW x texH) drawn at x, y, w x h, tinted (ARGB). */
	public static void blit(GuiGraphicsExtractor gr, Identifier tex, int x, int y, float u, float v, int w, int h, int texW, int texH,
			int color) {
		//? if >=1.21.2 {
		gr.blit(TEXTURED, tex, x, y, u, v, w, h, texW, texH, color);
		//?} else
		/*blit(gr, tex, x, y, u, v, w, h, w, h, texW, texH, color);*/
	}

	/** Part u, v, uw x vh of a texture drawn at x, y, w x h, tinted (ARGB). */
	public static void blit(GuiGraphicsExtractor gr, Identifier tex, int x, int y, float u, float v, int w, int h, int uw, int vh,
			int texW, int texH, int color) {
		//? if >=1.21.2 {
		gr.blit(TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, color);
		//?} else {
		/*// as 1.21.1's own coloured blit (GuiGraphics.innerBlit with a colour, not reachable from here)
		gr.flush();
		com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, tex);
		com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
		var m = gr.pose().last().pose();   /^ (JOML from 1.19.3, the game's own matrix before) ^/
		float a = (color >>> 24) / 255.0f, r = ((color >> 16) & 0xFF) / 255.0f, g = ((color >> 8) & 0xFF) / 255.0f, b = (color & 0xFF) / 255.0f;
		float u0 = u / texW, u1 = (u + uw) / texW, v0 = v / texH, v1 = (v + vh) / texH;
		//? if >=1.21 {
		var bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
				com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
		bb.addVertex(m, x, y, 0.0f).setUv(u0, v0).setColor(r, g, b, a);
		bb.addVertex(m, x, y + h, 0.0f).setUv(u0, v1).setColor(r, g, b, a);
		bb.addVertex(m, x + w, y + h, 0.0f).setUv(u1, v1).setColor(r, g, b, a);
		bb.addVertex(m, x + w, y, 0.0f).setUv(u1, v0).setColor(r, g, b, a);
		com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(bb.buildOrThrow());
		//?} else {
		/^var bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
		bb.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
		bb.vertex(m, x, y, 0.0f).uv(u0, v0).color(r, g, b, a).endVertex();
		bb.vertex(m, x, y + h, 0.0f).uv(u0, v1).color(r, g, b, a).endVertex();
		bb.vertex(m, x + w, y + h, 0.0f).uv(u1, v1).color(r, g, b, a).endVertex();
		bb.vertex(m, x + w, y, 0.0f).uv(u1, v0).color(r, g, b, a).endVertex();
		Mc.drawQuads(bb);
		^///?}
		com.mojang.blaze3d.systems.RenderSystem.disableBlend();
		*///?}
	}

	// ------------------------------------------------------------------ shapes

	public static void fill(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, int color) {
		if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) {
			return;
		}
		push(gr);
		translate(gr, x0, y0);
		scale(gr, (x1 - x0) / 16.0f, (y1 - y0) / 16.0f);
		gr.fill(0, 0, 16, 16, color);
		pop(gr);
	}

	public static void line(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, float thick, int color) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-4f) {
			return;
		}
		push(gr);
		translate(gr, x0, y0);
		rotate(gr, (float) Math.atan2(dy, dx));
		translate(gr, 0.0f, -thick * 0.5f);
		scale(gr, len / 16.0f, thick / 16.0f);
		gr.fill(0, 0, 16, 16, color);
		pop(gr);
	}

	public static void frame(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, float t, int color) {
		fill(gr, x0, y0, x1, y0 + t, color);
		fill(gr, x0, y1 - t, x1, y1, color);
		fill(gr, x0, y0 + t, x0 + t, y1 - t, color);
		fill(gr, x1 - t, y0 + t, x1, y1 - t, color);
	}

	public static void disc(GuiGraphicsExtractor gr, float cx, float cy, float r, int color) {
		int rows = Math.max(6, Math.round(r * g * 2.0f));
		float step = 2.0f * r / rows;
		for (int i = 0; i < rows; i++) {
			float y = -r + (i + 0.5f) * step;
			float half = (float) Math.sqrt(Math.max(0.0f, r * r - y * y));
			fill(gr, cx - half, cy + y - step * 0.5f, cx + half, cy + y + step * 0.5f, color);
		}
	}

	public static void ring(GuiGraphicsExtractor gr, float cx, float cy, float r, float t, int color) {
		int n = Math.max(16, Math.round(r * g * 1.2f));
		float px = cx + r;
		float py = cy;
		for (int i = 1; i <= n; i++) {
			double a = 2.0 * Math.PI * i / n;
			float x = cx + (float) Math.cos(a) * r;
			float y = cy + (float) Math.sin(a) * r;
			line(gr, px, py, x, y, t, color);
			px = x;
			py = y;
		}
	}

	/** Filled triangle (any winding), drawn as thin slices. */
	public static void tri(GuiGraphicsExtractor gr, float ax, float ay, float bx, float by, float cx, float cy, int color) {
		float minY = Math.min(ay, Math.min(by, cy));
		float maxY = Math.max(ay, Math.max(by, cy));
		int rows = Math.max(3, Math.round((maxY - minY) * g));
		float step = (maxY - minY) / rows;
		for (int i = 0; i < rows; i++) {
			float y = minY + (i + 0.5f) * step;
			float lo = Float.MAX_VALUE;
			float hi = -Float.MAX_VALUE;
			float[][] e = {{ax, ay, bx, by}, {bx, by, cx, cy}, {cx, cy, ax, ay}};
			for (float[] s : e) {
				if ((y >= s[1] && y <= s[3]) || (y >= s[3] && y <= s[1])) {
					float t = Math.abs(s[3] - s[1]) < 1e-6f ? 0.0f : (y - s[1]) / (s[3] - s[1]);
					float x = s[0] + (s[2] - s[0]) * t;
					lo = Math.min(lo, x);
					hi = Math.max(hi, x);
				}
			}
			if (hi > lo) {
				fill(gr, lo, y - step * 0.5f, hi, y + step * 0.5f, color);
			}
		}
	}

	// ------------------------------------------------------------------ text

	private static final int BAKE = 40;
	private static final int ATLAS_W = 1024;
	private static final int ATLAS_H = 512;
	private static final String EXTRA = "·°×–—…←↑→↓±½¼é•";
	private static final Identifier FONT_ID = Identifier.fromNamespaceAndPath("realcamera", "ui_font");
	private static final float[] ADV = new float[0x2200];
	private static final short[] GX = new short[0x2200];
	private static final short[] GY = new short[0x2200];
	private static final short[] GW = new short[0x2200];
	private static boolean fontReady;
	private static boolean fontFailed;
	//? if >=26.4 {
	/*static final net.minecraft.client.gui.GuiPipeline TEXTURED = net.minecraft.client.gui.GuiPipeline.TEXTURED;
	*///?} else if >=1.21.6 {
	static final com.mojang.blaze3d.pipeline.RenderPipeline TEXTURED = RenderPipelines.GUI_TEXTURED;
	//?} else if >=1.21.2 {
	/*static final java.util.function.Function<Identifier, net.minecraft.client.renderer.RenderType> TEXTURED =
			net.minecraft.client.renderer.RenderType::guiTextured;
	*///?}
	private static String fontName = "";

	public static String fontName() {
		return fontName;
	}

	private static void ensureFont() {
		if (fontReady || fontFailed) {
			return;
		}
		try {
			Font base = null;
			String windir = System.getenv("WINDIR");
			if (windir != null) {
				for (String f : new String[] {"segoeui.ttf", "tahoma.ttf", "arial.ttf"}) {
					File file = new File(windir, "Fonts/" + f);
					if (file.isFile()) {
						base = Font.createFont(Font.TRUETYPE_FONT, file);
						fontName = f;
						break;
					}
				}
			}
			if (base == null) {
				base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
				fontName = "sans-serif";
			}
			BufferedImage img = new BufferedImage(ATLAS_W, ATLAS_H, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g2 = img.createGraphics();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			// the line (ascent + descent) is BAKE pixels high, as the Zelda menu bakes it
			FontMetrics probe = g2.getFontMetrics(base.deriveFont(100.0f));
			float size = 100.0f * BAKE / (probe.getAscent() + probe.getDescent());
			Font font = base.deriveFont(size);
			g2.setFont(font);
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(java.awt.Color.WHITE);
			int x = 2;
			int y = 2;
			StringBuilder chars = new StringBuilder();
			for (char c = 32; c < 127; c++) {
				chars.append(c);
			}
			chars.append(EXTRA);
			for (int i = 0; i < chars.length(); i++) {
				char c = chars.charAt(i);
				if (!font.canDisplay(c)) {
					continue;
				}
				float adv = (float) font.getStringBounds(String.valueOf(c), g2.getFontRenderContext()).getWidth();
				int cw = (int) Math.ceil(adv) + 6;
				if (x + cw + 2 > ATLAS_W) {
					x = 2;
					y += BAKE + 6;
				}
				g2.drawString(String.valueOf(c), x + 3, y + fm.getAscent());
				ADV[c] = adv;
				GX[c] = (short) x;
				GY[c] = (short) y;
				GW[c] = (short) cw;
				x += cw + 2;
			}
			g2.dispose();
			NativeImage ni = new NativeImage(ATLAS_W, ATLAS_H, true);
			for (int py = 0; py < ATLAS_H; py++) {
				for (int pxl = 0; pxl < ATLAS_W; pxl++) {
					int a = img.getRGB(pxl, py) >>> 24;
					Mc.setPixel(ni, pxl, py, (a << 24) | 0xFFFFFF);
				}
			}
			Mc.addTexture(FONT_ID, "realcamera ui font", ni, true);
			fontReady = true;
			PhotoControls.LOGGER.info("[Photo Mode] menu font: {}", fontName);
		} catch (Throwable t) {
			fontFailed = true;
			PhotoControls.LOGGER.warn("[Photo Mode] menu font could not be made ({}); using the game's font", t.toString());
		}
	}

	/** The menu font has the letters of English only: a folder or key with others in its name is drawn in the game's own font. */
	private static boolean otherLetters(String s) {
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c >= ADV.length || c > 126 && ADV[c] <= 0.0f) {
				return true;
			}
		}
		return false;
	}

	public static float textW(String s, float size) {
		ensureFont();
		if (!fontReady || otherLetters(s)) {
			return Minecraft.getInstance().font.width(s) * size / 9.0f;
		}
		float wsum = 0.0f;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			wsum += c < ADV.length ? (ADV[c] > 0.0f ? ADV[c] : ADV['?']) : ADV['?'];
		}
		return wsum * size / BAKE;
	}

	public static float textW(String s) {
		return textW(s, TEXT);
	}

	/** Text with its top-left at x, y; size = line height in units. */
	public static void text(GuiGraphicsExtractor gr, String s, float x, float y, float size, int color, boolean shadow) {
		ensureFont();
		if (s.isEmpty() || (color >>> 24) == 0) {
			return;
		}
		if (!fontReady || otherLetters(s)) {
			push(gr);
			translate(gr, x, y);
			scale(gr, size / 9.0f, size / 9.0f);
			//? if >=26.1 {
			gr.text(Minecraft.getInstance().font, s, 0, 0, color, shadow);
			//?} else
			/*gr.drawString(Minecraft.getInstance().font, s, 0, 0, color, shadow);*/
			pop(gr);
			return;
		}
		if (shadow) {
			int dark = (color & 0xFF000000) | (((color >> 16) & 0xFF) / 4 << 16) | (((color >> 8) & 0xFF) / 4 << 8)
					| ((color & 0xFF) / 4);
			run(gr, s, x + 1.0f, y + 1.0f, size, dark);
		}
		run(gr, s, x, y, size, color);
	}

	private static void run(GuiGraphicsExtractor gr, String s, float x, float y, float size, int color) {
		push(gr);
		translate(gr, x, y);
		scale(gr, size / BAKE, size / BAKE);
		float pen = 0.0f;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c >= ADV.length || ADV[c] <= 0.0f) {
				c = '?';
			}
			if (c != ' ') {
				blit(gr, FONT_ID, Math.round(pen) - 3, 0, GX[c], GY[c], GW[c], BAKE + 4,
						ATLAS_W, ATLAS_H, color);
			}
			pen += ADV[c];
		}
		pop(gr);
	}

	public static void text(GuiGraphicsExtractor gr, String s, float x, float y, int color, boolean shadow) {
		text(gr, s, x, y, TEXT, color, shadow);
	}

	public static void textCentered(GuiGraphicsExtractor gr, String s, float cx, float y, float size, int color, boolean shadow) {
		text(gr, s, cx - textW(s, size) * 0.5f, y, size, color, shadow);
	}

	/** Centred, shrunk to fit maxW (not below 55 %), as the Zelda menu does. */
	public static void textFit(GuiGraphicsExtractor gr, String s, float cx, float y, float size, float maxW, int color,
			boolean shadow) {
		float wd = textW(s, size);
		float kk = wd > maxW && wd > 0.0f ? Math.max(0.55f, maxW / wd) : 1.0f;
		text(gr, s, cx - wd * kk * 0.5f, y + size * (1.0f - kk) * 0.6f, size * kk, color, shadow);
	}
}
