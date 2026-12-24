pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
		maven("https://maven.minecraftforge.net/") { name = "Forge" }
	}
	plugins {
		id("net.neoforged.moddev") version "2.0.150"
		id("net.neoforged.moddev.legacyforge") version "2.0.150"
		id("net.minecraftforge.gradle") version "7.0.42"
		id("net.minecraftforge.jarjar") version "0.2.3"
	}
}

plugins {
	id("dev.kikugie.stonecutter") version "0.10.1"
	id("dev.kikugie.loom-back-compat") version "0.4.3"
}

// One source tree for every Minecraft version and loader, as Photomode (E:\Claude\Minecraft\Photomode): lines that differ
// are marked with //? comments in src (Stonecutter). Version numbers of each: stonecutter.properties.toml.
stonecutter {
	create(rootProject) {
		fun match(version: String, vararg loaders: String) {
			for (loader in loaders) version("$version-$loader", version).buildscript("build.$loader.gradle.kts")
		}
		// Forge before 1.20.2: ModDevGradle's legacyforge plugin (ForgeGradle 7 starts at 1.20.6)
		fun legacy(version: String, loader: String) {
			version("$version-$loader", version).buildscript("build.$loader-legacy.gradle.kts")
		}
		match("1.18.2", "fabric")
		legacy("1.18.2", "forge")
		match("1.19.2", "fabric")
		legacy("1.19.2", "forge")
		match("1.20.1", "fabric")
		legacy("1.20.1", "forge")
		match("1.20.4", "fabric", "neoforge")
		match("1.20.6", "fabric", "neoforge")
		match("1.21.1", "fabric", "neoforge")
		match("1.21.4", "fabric", "neoforge", "forge")
		match("1.21.8", "fabric", "neoforge", "forge")
		match("1.21.10", "fabric", "neoforge", "forge")
		match("1.21.11", "fabric", "neoforge", "forge")
		match("26.1.2", "fabric", "neoforge", "forge")
		match("26.2", "fabric", "neoforge", "forge")
		match("26.3", "fabric", "neoforge", "forge")
		match("26.4", "fabric", "neoforge", "forge")
		vcsVersion = "26.2-fabric"
	}
}

rootProject.name = "realcamera"
