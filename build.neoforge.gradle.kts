import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
	id("net.neoforged.moddev")   // NeoForge's ModDevGradle (version: settings.gradle.kts)
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-neoforge"

val javaVersion = if (sc.current.parsed >= "26.1") 25 else if (sc.current.parsed >= "1.20.5") 21 else 17

// -Ppm.loader.<node>=<build> (e.g. -Ppm.loader.26.2-forge=65.1.0) builds against another NeoForge build (to try the lowest one the metadata allows: deps.neoforge_min)
val loaderBuild = (findProperty("pm.loader.${project.name}") as String?) ?: sc.properties["deps.neoforge"]

neoForge {
	version = loaderBuild
	mods {
		register("realcamera") { sourceSet(sourceSets.main.get()) }
	}
}

tasks.withType<JavaCompile>().configureEach {
	if (javaVersion >= 22) options.release = javaVersion
	else {   // java.lang.foreign (video recording) is a preview in Java 21: there, but only "release" builds refuse it
		sourceCompatibility = "$javaVersion"
		targetCompatibility = "$javaVersion"
	}
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "3000"))
	// The plugin compiles with the Java the Minecraft version wants (21 before 26.1); there java.lang.foreign is a
	// preview. Compile with the build's own Java (25) and 21 bytecode instead, as Loom does for Fabric.
	if (javaVersion < 22) javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(25) }
}

java {
	withSourcesJar()
}

// The resource steps shared by every loader: gradle/resources.gradle.kts.
extra["pm.props"] = mapOf("version" to "${sc.properties["mod.version"]}", "minecraft" to "${sc.properties["mod.mc_compat"]}",
	"java" to "$javaVersion", "loader" to sc.properties["deps.neoforge_min"])   // the lowest build checked to work
extra["pm.meta"] = listOf("META-INF/neoforge.mods.toml")
extra["pm.newLoot"] = sc.current.parsed >= "26.3"
extra["pm.drop"] = listOf("fabric.mod.json", "META-INF/mods.toml")
extra["pm.skip"] = (sc.properties.getOrNull("mixins.skip") ?: "").split(' ').filter { it.isNotEmpty() } + "KeyShareMixin" + "ForgeTickMixin" +   // KeyShareMixin: Fabric only, NeoForge looks its keys up itself
	(if (sc.current.parsed >= "1.21.11") listOf("ForgeStopMixin") else listOf())   // NeoForge 21.1 has no client-stopping event
extra["pm.oldDepth"] = sc.current.parsed < "26.2"
extra["pm.triangle"] = sc.current.parsed >= "26.4"
extra["pm.legacyPost"] = sc.current.parsed < "1.21.5"
extra["pm.postQuad"] = sc.current.parsed >= "1.21.5" && sc.current.parsed < "1.21.10"
extra["pm.spirv"] = sc.current.parsed >= "26.3"
extra["pm.oldItemModels"] = sc.current.parsed < "1.21.4"
extra["pm.oldIngredients"] = sc.current.parsed < "1.21.2"
extra["pm.oldDataFolders"] = sc.current.parsed < "1.21"
extra["pm.oldResult"] = sc.current.parsed < "1.20.5"
// Sources this version has no use for, and the optional integrations (Mod Menu is Fabric's; no JEI here yet).
extra["pm.mc"] = sc.current.version
apply(from = rootProject.file("gradle/sources.gradle.kts"))
sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/config/ModMenuIntegration.java", "com/itsthejimjam/realcamera/client/config/PhotoConfigScreen.java", "com/itsthejimjam/realcamera/client/jei/**", "com/itsthejimjam/realcamera/legacy/net/**") }   // legacy/net: over Fabric API

apply(from = rootProject.file("gradle/resources.gradle.kts"))

tasks.named("createMinecraftArtifacts") {
	dependsOn("stonecutterGenerate")
	usesService(StonecutterTaskMutexService.create(gradle, name))
}

tasks.withType<Jar>().configureEach {
	from(rootProject.file("LICENSE")) { rename { "${it}_realcamera" } }
}

// Background test client (never part of the shipped jar), see CLAUDE.md "Testing" and docs/porting-notes.md: the
// test sources run as a second mod (realcamera_test) on our test harness; run folder build/run/clientGameTest as Fabric's.
apply(from = rootProject.file("gradle/testrun.gradle.kts"))
val gametest = sourceSets.create("gametest") {
	java.exclude("**/test/RdcClientTest.java")   // 26.2 Fabric's full test
	compileClasspath += sourceSets.main.get().output
	runtimeClasspath += sourceSets.main.get().output
}
neoForge {
	addModdingDependenciesTo(gametest)
	mods {
		register("realcamera_test") { sourceSet(gametest) }
	}
	runs {
		// A server without a client (the game's own test server: no EULA to accept): the mod must load and register there.
		// It ends by itself, saying there are no tests to run.
		register("serverCheck") {
			type = "gameTestServer"
			gameDirectory = file("build/run/serverCheck")
			loadedMods = listOf(mods["realcamera"])
		}
		register("clientGameTest") {
			client()
			gameDirectory = file("build/run/clientGameTest")
			sourceSet = gametest
			loadedMods = listOf(mods["realcamera"], mods["realcamera_test"])
			systemProperty("pm.harness", "1")
			jvmArgument("-javaagent:${extra["pm.agentJar"]}")
			programArguments.addAll("--username", "Player0")   // the name (and so the skin) Fabric's test client has
			// no calls to Mojang's online services: the game's own offline developer mode (an option from 1.21.10 on)
			if (sc.current.parsed >= "1.21.10") programArguments.add("--offlineDeveloperMode")
			// NeoForge's dev runtime switches the game's GL draw validation on (SharedConstants.IS_RUNNING_IN_IDE = not
			// production; GlRenderPass.VALIDATION). It reads 16 vertex-binding slots, and Iris's pipelines have fewer, so
			// Iris's hand pass crashes there (ArrayIndexOutOfBounds in validateDraw). Fabric's runs and players' games
			// have no validation: with Iris in the run folder (bgtest.sh iris) it is switched off the same way.
			if (file("build/run/clientGameTest/mods").listFiles()?.any { it.name.startsWith("iris-") } == true)
				systemProperty("neoforge.disableGlValidation", "true")
		}
	}
}
// NeoForge's own early loading window stays off (it would show before the game's hidden one): FML reads that only
// from config/fml.toml in the run folder (FMLConfig, earlyWindowControl; no system property).
tasks.named("runClientGameTest") {
	doFirst {
		val f = file("build/run/clientGameTest/config/fml.toml")
		f.parentFile.mkdirs()
		val keys = mapOf("earlyWindowControl" to "false", "versionCheck" to "false")   // no window, nothing asked from the net
		val lines = if (f.exists()) f.readLines().filter { l -> keys.keys.none { l.trimStart().startsWith(it) } } else listOf()
		f.writeText((lines + keys.map { "${it.key} = ${it.value}" }).joinToString("\n") + "\n")
		// From 21.11 NeoForge also wraps the GPU device in its Blaze3D validation layer when not in production
		// (NeoForgeClientConfig.enableB3DValidationLayer, default !FMLEnvironment.isProduction()); Iris casts the
		// device to GlDevice and crashes at start. Players' games have it off; with Iris in the run folder it goes
		// off here too (config/neoforge-client.toml, read before the device is made).
		val c = file("build/run/clientGameTest/config/neoforge-client.toml")
		val iris = file("build/run/clientGameTest/mods").listFiles()?.any { it.name.startsWith("iris-") } == true
		val kept = if (c.exists()) c.readLines().filter { !it.trimStart().startsWith("enableB3DValidationLayer") } else listOf()
		if (iris) c.writeText((kept + "enableB3DValidationLayer = false").joinToString("\n") + "\n")
		else if (c.exists()) c.writeText(kept.joinToString("\n") + "\n")
	}
}
tasks.named<ProcessResources>("processGametestResources") {
	exclude("fabric.mod.json", "META-INF/mods.toml")
}
// NeoForge 20.4's loader (FML 2) reads META-INF/mods.toml, with the same keys ([[mixins]], type = "required" read
// in its ModFileParser / ModInfo); neoforge.mods.toml from 20.5
if (sc.current.parsed < "1.20.5") listOf("processResources", "processGametestResources").forEach { t ->
	tasks.named<ProcessResources>(t) { rename("neoforge\\.mods\\.toml", "mods.toml") }
}

// PM_JAVA=<java folder>: the test client runs on that Java (what players of the version have).
System.getenv("PM_JAVA")?.let { home ->
	tasks.withType<JavaExec>().configureEach { setExecutable("$home/bin/java.exe") }
}

// Every version's jar in build/libs/<mod version>.
tasks.register<Copy>("collect") {
	from(tasks.named<Jar>("jar").flatMap { it.archiveFile })
	into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
}

// The test mod as a jar of its own, for the release jar in a real install (tools/realtest.sh). Never shipped.
tasks.register<Jar>("testModJar") {
	from(gametest.output)
	archiveBaseName = "rdctest"
	destinationDirectory = layout.buildDirectory.dir("testmod")
}
