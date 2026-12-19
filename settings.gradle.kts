pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
		maven("https://maven.minecraftforge.net/") { name = "Forge" }
	}
}

plugins {
	id("dev.kikugie.stonecutter") version "0.10.1"
	id("dev.kikugie.loom-back-compat") version "0.4.3"
}

// One source tree for every Minecraft version and loader, as Photomode (E:\Claude\Minecraft\Photomode): lines that differ
// are marked with //? comments in src (Stonecutter). Version numbers of each: stonecutter.properties.toml.
// Fabric first (James 2026-12-19); NeoForge / Forge come after.
stonecutter {
	create(rootProject) {
		fun match(version: String, vararg loaders: String) {
			for (loader in loaders) version("$version-$loader", version).buildscript("build.$loader.gradle.kts")
		}
		match("1.18.2", "fabric")
		match("1.19.2", "fabric")
		match("1.20.1", "fabric")
		match("1.20.4", "fabric")
		match("1.20.6", "fabric")
		match("1.21.1", "fabric")
		match("1.21.4", "fabric")
		match("1.21.8", "fabric")
		match("1.21.10", "fabric")
		match("1.21.11", "fabric")
		match("26.1.2", "fabric")
		match("26.2", "fabric")
		match("26.3", "fabric")
		match("26.4", "fabric")
		vcsVersion = "26.2-fabric"
	}
}

rootProject.name = "realcamera"
