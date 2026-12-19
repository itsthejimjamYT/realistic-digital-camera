package com.itsthejimjam.realcamera.test.harness.mixin;

import java.nio.file.Files;
import java.nio.file.Path;

import com.itsthejimjam.realcamera.test.harness.impl.WorldBuilderImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=1.19
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
//? if >=1.19.3
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
//? if >=1.19.3
import net.minecraft.server.RegistryLayer;
//? if >=1.19
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.level.storage.LevelStorageSource;

/**
 * A world for a dedicated server is made with the game's own Create World screen: when the screen has made it, its
 * level data is written to the server's world folder instead of being opened, and the new save is removed again.
 */
//? if >=1.19 {
@Mixin(WorldOpenFlows.class)
//?} else
/*@Mixin(net.minecraft.client.Minecraft.class)*/
public class LevelDataMixin {
	//? if <1.19 {
	/*/^ before 1.19 the screen hands its settings to Minecraft.createLevel and has made no folder yet ^/
	@Inject(method = "createLevel", at = @At("HEAD"), cancellable = true)
	private void pm$forServer(String folder, net.minecraft.world.level.LevelSettings settings, net.minecraft.core.RegistryAccess registries,
			net.minecraft.world.level.levelgen.WorldGenSettings gen, CallbackInfo ci) {
		Path to = WorldBuilderImpl.saveLevelDataTo;
		if (to == null) {
			return;
		}
		ci.cancel();
		try {
			Files.createDirectories(to);
			CompoundTag root = new CompoundTag();
			var data = new net.minecraft.world.level.storage.PrimaryLevelData(settings, gen, com.mojang.serialization.Lifecycle.stable());
			root.put("Data", data.createTag(registries, null));
			NbtIo.writeCompressed(root, to.resolve("level.dat").toFile());
		} catch (Exception e) {
			throw new RuntimeException("Could not write the dedicated server's level data", e);
		}
	}
	*///?} else {
	@Inject(method = "createLevelFromExistingSettings", at = @At("HEAD"), cancellable = true)
	//? if >=26.1 {
	private void pm$forServer(LevelStorageSource.LevelStorageAccess access, ReloadableServerResources resources,
			LayeredRegistryAccess<RegistryLayer> registries, net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings data,
			java.util.Optional<net.minecraft.world.level.gamerules.GameRules> rules, CallbackInfo ci) {
	//?} else if >=1.19.3 {
	/*private void pm$forServer(LevelStorageSource.LevelStorageAccess access, ReloadableServerResources resources,
			LayeredRegistryAccess<RegistryLayer> registries, net.minecraft.world.level.storage.WorldData data, CallbackInfo ci) {
	*///?} else {
	/*private void pm$forServer(LevelStorageSource.LevelStorageAccess access, ReloadableServerResources resources,
			net.minecraft.core.RegistryAccess.Frozen registries, net.minecraft.world.level.storage.WorldData data, CallbackInfo ci) {
	*///?}
		Path to = WorldBuilderImpl.saveLevelDataTo;
		if (to == null) {
			return;
		}
		ci.cancel();
		try {
			Files.createDirectories(to);
			CompoundTag root = new CompoundTag();
			//? if >=26.1 {
			root.put("Data", data.data().createTag(null));
			NbtIo.writeCompressed(root, to.resolve("level.dat"));
			try (var stored = new net.minecraft.world.level.storage.SavedDataStorage(to.resolve("data"),
					net.minecraft.util.datafix.DataFixers.getDataFixer(), registries.compositeAccess())) {
				stored.set(net.minecraft.world.level.levelgen.WorldGenSettings.TYPE, data.genSettings());
				rules.ifPresent(r -> stored.set(net.minecraft.world.level.gamerules.GameRuleMap.TYPE, ((GameRulesAccess) r).pm$rules()));
				stored.saveAndJoin();
			}
			//?} else if >=1.20.3 {
			/*root.put("Data", data.createTag(registries.compositeAccess(), null));
			NbtIo.writeCompressed(root, to.resolve("level.dat"));
			*///?} else if >=1.19.3 {
			/*root.put("Data", data.createTag(registries.compositeAccess(), null));
			NbtIo.writeCompressed(root, to.resolve("level.dat").toFile());
			*///?} else {
			/*root.put("Data", data.createTag(registries, null));
			NbtIo.writeCompressed(root, to.resolve("level.dat").toFile());
			*///?}
			access.deleteLevel();
			access.close();
		} catch (Exception e) {
			throw new RuntimeException("Could not write the dedicated server's level data", e);
		}
	}
	//?}
}
