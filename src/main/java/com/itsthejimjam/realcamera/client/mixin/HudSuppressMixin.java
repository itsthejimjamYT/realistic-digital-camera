package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.PhotoCapture;

//? if >=26.2 {
import net.minecraft.client.gui.Hud;
//?} else
/*import net.minecraft.client.gui.Gui;*/

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the vanilla HUD clutter (hotbar, crosshair, effect icons) while photo mode is
 * active, without using F1-style full-hide — the overlay message layer stays alive so
 * action-bar text still works. Matches Realistic Digital Camera's {@code HudSuppressMixin}.
 *
 * <p>During an actual capture the WHOLE HUD extraction is cancelled. Third-party HUDs
 * (minimaps, light-level overlays, …) are woven into {@code Hud.extractRenderState} by
 * Fabric's HUD-element system, so they'd otherwise be composited into
 * {@code minecraft:main} and baked into the saved photo. Our own {@link
 * com.itsthejimjam.realcamera.client.SettingsOverlay} already self-suppresses while
 * {@code PhotoCapture.wantsBigFrame()}, so nothing of ours is lost — except during the
 * real-time wait of a long exposure, where {@code SettingsOverlay} draws a small
 * progress readout instead, on the (large majority of) frames that won't actually be
 * grabbed as a sub-frame sample ({@code PhotoCapture.showProgressThisFrame()}), so the
 * player isn't staring at nothing for up to 30 real seconds — and the readout never
 * bakes into the photo since it's never drawn on a frame that IS sampled. The vanilla
 * crosshair/hotbar/effects stay hidden throughout regardless (they're cancelled
 * separately, unconditionally on {@code isActive()}, below).
 */
//? if >=26.2 {
@Mixin(Hud.class)
//?} else
/*@Mixin(Gui.class)*/
public class HudSuppressMixin {

	@Inject(
			//? if neoforge && >=26.1 {
			/*// NeoForge splits the hotbar and its decorations into layers of their own: the same parts, one by one
			method = {"extractCrosshair", "extractEffects", "extractHotbar", "extractHealthLevel", "extractArmorLevel",
					"extractFoodLevel", "extractVehicleHealth", "extractAirLevel", "extractContextualInfoBarBackground",
					"extractExperienceLevel", "extractContextualInfoBar", "maybeExtractSelectedItemName", "maybeExtractSpectatorTooltip"},
			*///?} else if neoforge && >=1.20.5 && <1.21.8 {
			/*// NeoForge 21.1: the layers before the contextual info bar (VanillaGuiLayers in Gui's constructor)
			method = {"renderCrosshair", "renderEffects", "renderHotbar", "renderHealthLevel", "renderArmorLevel",
					"renderFoodLevel", "maybeRenderVehicleHealth", "renderAirLevel", "maybeRenderJumpMeter",
					"maybeRenderExperienceBar", "renderExperienceLevel", "maybeRenderSelectedItemName", "maybeRenderSpectatorTooltip"},
			*///?} else if neoforge && >=1.20.5 {
			/*method = {"renderCrosshair", "renderEffects", "renderHotbar", "renderHealthLevel", "renderArmorLevel",
					"renderFoodLevel", "renderVehicleHealth", "renderAirLevel", "renderContextualInfoBarBackground",
					"renderExperienceLevel", "renderContextualInfoBar", "maybeRenderSelectedItemName", "maybeRenderSpectatorTooltip"},
			*///?} else if neoforge && <1.20.5 {
			/*// NeoForge 20.4: Fabric's list before 1.20.5, but its Gui has a second renderSelectedItemName (with a shift)
			method = {"renderCrosshair", "renderHotbar", "renderJumpMeter", "renderExperienceBar", "renderPlayerHealth",
					"renderVehicleHealth", "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;)V",
					"renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V", "renderEffects"},
			*///?} else if >=26.1 {
			method = {"extractCrosshair", "extractHotbarAndDecorations", "extractEffects"},
			//?} else if >=1.20.5 && <1.21.8 {
			/*// (the level's number is a layer of its own here, from 1.21.6 on part of the hotbar's)
			method = {"renderCrosshair", "renderHotbarAndDecorations", "renderExperienceLevel", "renderEffects"},
			*///?} else if >=1.20.5 {
			/*method = {"renderCrosshair", "renderHotbarAndDecorations", "renderEffects"},
			*///?} else {
			/*method = {"renderCrosshair", "renderHotbar", "renderJumpMeter", "renderExperienceBar", "renderPlayerHealth",
					"renderVehicleHealth", "renderSelectedItemName", "renderEffects"},
			*///?}
			at = @At("HEAD"),
			cancellable = true)
	private void realcamera$suppressVanillaHud(CallbackInfo ci) {
		if (FilterSession.isActive() && (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame())) {
			ci.cancel();
		}
	}

	//? if >=26.1 {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "render", at = @At("HEAD"), cancellable = true)*/
	private void realcamera$suppressAllHudWhileCapturing(CallbackInfo ci) {
		if (FilterSession.isActive() && PhotoCapture.wantsBigFrame() && !PhotoCapture.showProgressThisFrame()) {
			ci.cancel();
		}
	}
}
