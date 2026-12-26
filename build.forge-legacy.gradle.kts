// Forge (MinecraftForge) for Minecraft 1.20.1, with ModDevGradle's legacyforge plugin (version: settings.gradle.kts).
// Why not ForgeGradle 7 (build.forge.gradle.kts): FG7 handles Forge for 1.20.4 and older only with its experimental
// renamer; ForgeGradle 6 needs Gradle 8. MDG legacyforge runs on this Gradle and does the SRG remapping of 1.20.1
// (reobfJar, mixin refmap). settings.gradle.kts picks this file with `legacy("1.20.1", "forge")`.
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
	id("net.neoforged.moddev.legacyforge")
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-forge"

val javaVersion = 17
val mixinExtras = sc.properties.getOrNull("deps.mixinextras") ?: "0.5.4"   // Forge 47 has no MixinExtras of its own

legacyForge {
	enable {
		forgeVersion = "${sc.current.version}-${sc.properties["deps.forge"]}"
		// Off by default on a build server (CI=true): 1.18.2 then keeps the obfuscated parameter names, all the same, and our Slots do not compile
		isDisableRecompilation = false
	}
	mods {
		register("realcamera") { sourceSet(sourceSets.main.get()) }
	}
}

// Mixin on 1.20.1 Forge: the game runs on SRG names, so the jar's mixins need a refmap (made by Mixin's annotation
// processor) and the jar is remapped (reobfJar, done by the plugin for "jar").
mixin {
	add(sourceSets.main.get(), "realcamera.refmap.json")
	config("realcamera.mixins.json")
	config("realcamera.client.mixins.json")
}

dependencies {
	annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
	// MixinExtras (WrapOperation ...) goes inside our jar (MixinExtras README, Forge: jar-in-jar; it starts itself)
	compileOnly("io.github.llamalad7:mixinextras-common:$mixinExtras")
	annotationProcessor("io.github.llamalad7:mixinextras-common:$mixinExtras")
	implementation("io.github.llamalad7:mixinextras-forge:$mixinExtras")
	"jarJar"("io.github.llamalad7:mixinextras-forge:$mixinExtras")
}

// Before 1.19.3 the game does not ship JOML (it has its own com.mojang.math): the mod brings the version 1.19.3 ships,
// inside its jar (jar-in-jar) and on the dev run's class path
if (sc.current.parsed < "1.19.3") dependencies {
	implementation("org.joml:joml:1.10.5")
	"jarJar"("org.joml:joml:1.10.5")
	// (beside Photomode the one inside its jar serves: Forge refuses to start with JOML on the class path and in a jar)
	if (System.getenv("RDC_PHOTOMODE") == null) "additionalRuntimeClasspath"("org.joml:joml:1.10.5")
}

tasks.withType<JavaCompile>().configureEach {
	sourceCompatibility = "$javaVersion"
	targetCompatibility = "$javaVersion"
	// The plugin compiles with Java 17, which has no java.lang.foreign (video recording; on a Java 17 game it is left
	// unused by a runtime check). Compile with the build's own Java (25) and Java 17 bytecode, as the other loaders do.
	javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(25) }
	options.encoding = "UTF-8"
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "3000"))
}

java {
	withSourcesJar()
}

// The resource steps shared by every loader: gradle/resources.gradle.kts.
extra["pm.props"] = mapOf("version" to "${sc.properties["mod.version"]}", "minecraft" to "${sc.properties["mod.mc_compat"]}",
	"java" to "$javaVersion", "loader" to sc.properties["deps.forge_min"])   // the lowest build checked to work
extra["pm.meta"] = listOf("META-INF/mods.toml")
extra["pm.drop"] = listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")
// HudSuppressMixin: Forge 47 draws the HUD through ForgeGui's overlays (Gui.render is not called); Loader hides
// them with Forge's own RenderGuiEvent / RenderGuiOverlayEvent instead.
val skipped = (sc.properties.getOrNull("mixins.skip") ?: "").split(' ').filter { it.isNotEmpty() } + "HudSuppressMixin" +
	(if (sc.current.parsed >= "1.20") listOf("KeyShareMixin") else listOf())
extra["pm.skip"] = skipped
// Mixin's annotation processor (needed here for the SRG refmap) reads every @Mixin class it is given, so the mixins
// this version leaves out are not compiled at all.
sourceSets.main { skipped.forEach { java.exclude("com/itsthejimjam/realcamera/client/mixin/$it.java", "com/itsthejimjam/realcamera/mixin/$it.java") } }
extra["pm.oldDepth"] = true
extra["pm.triangle"] = false
extra["pm.legacyPost"] = sc.current.parsed < "1.21.5"
extra["pm.spirv"] = false
extra["pm.oldItemModels"] = sc.current.parsed < "1.21.4"
extra["pm.oldIngredients"] = sc.current.parsed < "1.21.2"
extra["pm.oldDataFolders"] = sc.current.parsed < "1.21"
extra["pm.oldResult"] = sc.current.parsed < "1.20.5"
// Sources this version has no use for, and the optional integrations (Mod Menu is Fabric's; no JEI here yet).
extra["pm.mc"] = sc.current.version
apply(from = rootProject.file("gradle/sources.gradle.kts"))
sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/config/ModMenuIntegration.java", "com/itsthejimjam/realcamera/client/config/PhotoConfigScreen.java", "com/itsthejimjam/realcamera/client/jei/**", "com/itsthejimjam/realcamera/legacy/net/**") }   // legacy/net: over Fabric API

apply(from = rootProject.file("gradle/resources.gradle.kts"))
// the refmap is named in the mixin list (Mixin finds it only that way)
tasks.named<ProcessResources>("processResources") {
	filesMatching(listOf("realcamera.mixins.json", "realcamera.client.mixins.json")) {
		filter { line -> if (line.trim().startsWith("\"package\"")) "$line\n\t\"refmap\": \"realcamera.refmap.json\"," else line }
	}
}

tasks.named("createMinecraftArtifacts") {
	dependsOn("stonecutterGenerate")
	usesService(StonecutterTaskMutexService.create(gradle, name))
}

tasks.withType<Jar>().configureEach {
	from(rootProject.file("LICENSE")) { rename { "${it}_realcamera" } }
}
// Forge 47 finds a mod's mixins only in its jar's manifest (the dev run names them on the command line instead)
tasks.named<Jar>("jar") { manifest { attributes("MixinConfigs" to "realcamera.mixins.json,realcamera.client.mixins.json") } }

// Background test client, as build.neoforge.gradle.kts (test mod realcamera_test on our harness, run folder
// build/run/clientGameTest). In the dev run the game has Mojang's names, so no refmap is needed for the test mixins.
apply(from = rootProject.file("gradle/testrun.gradle.kts"))
val gametest = sourceSets.create("gametest") {
	java.exclude("**/test/RdcClientTest.java")   // 26.2 Fabric's full test
	compileClasspath += sourceSets.main.get().output
	runtimeClasspath += sourceSets.main.get().output
}
// Shader-mod test runs (tools/bgtest.sh iris): other Forge mods (Oculus, Embeddium) ship with SRG names and the dev run
// has Mojang's, so their jars, put in build/run/clientGameTest/mods_srg, join the test run remapped by ModDevGradle
val srgMods = file("build/run/clientGameTest/mods_srg")
// (ModDevGradle 2.0.150's remapping configuration refuses plain files, so each jar is remapped by its RemapJar task)
srgMods.listFiles { f -> f.name.endsWith(".jar") }?.sortedBy { it.name }?.forEach { jar ->
	val remap = tasks.register<net.neoforged.moddevgradle.legacyforge.tasks.RemapJar>("remapSrgMod_" + jar.nameWithoutExtension.replace(Regex("[^A-Za-z0-9]"), "_")) {
		input.set(jar)
		obfuscation.configureSrgToNamedOperation(remapOperation)
		libraries.from(configurations["gametestCompileClasspath"])
		destinationDirectory.set(layout.buildDirectory.dir("mods_named"))
		archiveFileName.set(jar.name)
	}
	dependencies { "gametestRuntimeOnly"(files(remap.flatMap { it.archiveFile })) }
}
dependencies {   // the test mixins use MixinExtras too (the main jar carries it only inside, jar-in-jar)
	"gametestCompileOnly"("io.github.llamalad7:mixinextras-common:$mixinExtras")
	if (sc.current.parsed < "1.19.3") "gametestCompileOnly"("org.joml:joml:1.10.5")
	// the test run's classpath is the gametest set's: MixinExtras (a Forge mod there) must be on it to start
	"gametestRuntimeOnly"("io.github.llamalad7:mixinextras-forge:$mixinExtras")
}
legacyForge {
	addModdingDependenciesTo(gametest)
	mods {
		register("realcamera_test") { sourceSet(gametest) }
	}
	runs {
		register("clientGameTest") {
			client()
			gameDirectory = file("build/run/clientGameTest")
			sourceSet = gametest
			loadedMods = listOf(mods["realcamera"], mods["realcamera_test"])
			systemProperty("pm.harness", "1")
			jvmArgument("-javaagent:${extra["pm.agentJar"]}")
			programArguments.addAll("--mixin.config", "realcamera-harness.mixins.json",
				"--mixin.config", "realcamera-test.mixins.json", "--username", "Player0")
		}
	}
}
// Forge's early loading window stays off: config/fml.toml in the run folder (earlyWindowControl), as on newer Forge.
// Checked in Forge 47.4.29's fmlloader: earlyWindowControl = false makes ImmediateWindowHandler log "splash screen is
// disabled" and use its DummyProvider; its only message box (tinyfd) is in fmlearlydisplay's DisplayWindow, not loaded then.
tasks.named("runClientGameTest") {
	doFirst {
		val f = file("build/run/clientGameTest/config/fml.toml")
		f.parentFile.mkdirs()
		val keys = mapOf("earlyWindowControl" to "false", "versionCheck" to "false")
		val lines = if (f.exists()) f.readLines().filter { l -> keys.keys.none { l.trimStart().startsWith(it) } } else listOf()
		f.writeText((lines + keys.map { "${it.key} = ${it.value}" }).joinToString("\n") + "\n")
		// A new run folder starts with vsync off and the 120 fps cap (on 1.18.2 vsync in the hidden test window held every
		// frame ~80 ms; tools/suite.sh also sets it off before each part, since the game saves it on again).
		val o = file("build/run/clientGameTest/options.txt")
		if (!o.exists()) o.writeText("enableVsync:false\nmaxFps:120\nresourcePacks:[]\n")
	}
}
tasks.named<ProcessResources>("processGametestResources") {
	exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
}
// Forge 47 leaves a mod's assets out without a pack.mcmeta ("Missing metadata in pack mod:realcamera"): one per mod, with
// the game's own pack format (version.json's resource format: 1.18.2 8, 1.19.2 9, 1.20.1 15)
val packFormat = mapOf("1.18.2" to 8, "1.19.2" to 9, "1.20.1" to 15)[sc.current.version] ?: error("pack format of ${sc.current.version} not looked up")
for ((task, desc) in listOf("processResources" to "Realistic Digital Camera", "processGametestResources" to "Realistic Digital Camera tests")) {
	val dir = layout.buildDirectory.dir("pack-mcmeta/$task")
	val write = tasks.register("${task}PackMeta") {
		outputs.dir(dir)
		doLast {
			val f = dir.get().file("pack.mcmeta").asFile
			f.parentFile.mkdirs()
			f.writeText("{\"pack\": {\"description\": \"$desc\", \"pack_format\": $packFormat}}\n")
		}
	}
	tasks.named<ProcessResources>(task) { from(write) }
}

System.getenv("PM_JAVA")?.let { home ->
	// ModDevGradle gives the run a Java 17 launcher: cleared, or Gradle refuses the two together
	tasks.withType<JavaExec>().configureEach { javaLauncher.set(null as JavaLauncher?); setExecutable("$home/bin/java.exe") }
}

// Every version's jar in build/libs/<mod version>: the remapped jar with MixinExtras inside.
tasks.register<Copy>("collect") {
	from(tasks.named<Jar>("reobfJar").flatMap { it.archiveFile })
	into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
}

// The test mod as a jar of its own, for the release jar in a real install (tools/realtest.sh). Never shipped.
// Its mixins get a refmap and its classes SRG names, as the mod's own (RDC_TESTJAR: only then, the dev runs need neither).
if (System.getenv("RDC_TESTJAR") != null) {
	dependencies {
		"gametestAnnotationProcessor"("org.spongepowered:mixin:0.8.5:processor")
		"gametestAnnotationProcessor"("io.github.llamalad7:mixinextras-common:$mixinExtras")
	}
	val refmap = mixin.add(gametest, "rdctest.refmap.json")
	tasks.named<ProcessResources>("processGametestResources") {
		inputs.property("testJar", true)
		filesMatching("*.mixins.json") { filter { line -> if (line.trim().startsWith("\"package\"")) "$line\n\t\"refmap\": \"rdctest.refmap.json\"," else line } }
	}
	val dev = tasks.register<Jar>("testModDevJar") {
		from(gametest.output)
		from(refmap)
		dependsOn("compileGametestJava")
		archiveBaseName = "rdctest"
		archiveClassifier = "dev"
		destinationDirectory = layout.buildDirectory.dir("testmod")
		manifest { attributes("MixinConfigs" to "realcamera-harness.mixins.json,realcamera-test.mixins.json") }
	}
	tasks.register<net.neoforged.moddevgradle.legacyforge.tasks.RemapJar>("testModJar") {
		dependsOn("compileGametestJava")
		input.set(dev.flatMap { it.archiveFile })
		obfuscation.configureNamedToSrgOperation(remapOperation)
		remapOperation.mappings.from(layout.buildDirectory.file("mixin/rdctest.refmap.json.mappings.tsrg"))
		libraries.from(gametest.compileClasspath)
		archiveBaseName = "rdctest"
		destinationDirectory = layout.buildDirectory.dir("testmod")
	}
}
