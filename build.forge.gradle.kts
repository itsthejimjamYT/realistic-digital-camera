// Forge (MinecraftForge) 1.20.6 and later, with ForgeGradle 7 (version: settings.gradle.kts). Why this plugin:
// ForgeGradle 6 needs Gradle 8 (this build runs Gradle 9); ForgeGradle 7 needs Gradle 9.3+ and natively supports
// Forge for Minecraft 1.20.6 and later (26.x included). It applies per subproject, beside Loom and ModDevGradle, as
// Stonecutter picks this file for the "-forge" versions. Forge 1.20.1 uses build.forge-legacy.gradle.kts
// (ModDevGradle's legacyforge plugin): ForgeGradle 7 handles 1.20.4 and older only with its experimental renamer.
plugins {
	java
	id("net.minecraftforge.gradle")
	id("net.minecraftforge.jarjar")
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-forge"

val javaVersion = if (sc.current.parsed >= "26.1") 25 else if (sc.current.parsed >= "1.20.5") 21 else 17
// -Ppm.loader.<node>=<build> (e.g. -Ppm.loader.26.2-forge=65.1.0) builds against another Forge build (to try the lowest one the metadata allows: deps.forge_min)
val forgeVersion = "${sc.current.version}-${(findProperty("pm.loader.${project.name}") as String?) ?: sc.properties["deps.forge"]}"

minecraft {
	// Minecraft before 26.1 is obfuscated: Mojang's names (Forge 1.20.6+ runs on them too, so no remapping)
	if (sc.current.parsed < "26.1") mappings("official", sc.current.version)
}

repositories {
	minecraft.mavenizer(this)
	maven(fg.forgeMaven)
	maven(fg.minecraftLibsMaven)
	mavenCentral()
}

// (registered before the dependencies: it makes the "jarJar" configuration they use)
if (sc.properties.getOrNull("deps.mixinextras") != null) {
	jarJar.register {
		archiveClassifier = null
		duplicatesStrategy = DuplicatesStrategy.EXCLUDE   // the license is in the slim jar already
	}
	tasks.named<Jar>("jar") { archiveClassifier = "slim" }
}

dependencies {
	implementation(minecraft.dependency("net.minecraftforge:forge:$forgeVersion"))
	// MixinExtras (WrapOperation ...): put inside our jar where this Forge doesn't come with it (stonecutter.properties.toml,
	// deps.mixinextras; Forge's own list of libraries says which ones do). MixinExtras starts itself as a mod there.
	sc.properties.getOrNull("deps.mixinextras")?.let { me ->
		compileOnly("io.github.llamalad7:mixinextras-common:$me")
		annotationProcessor("io.github.llamalad7:mixinextras-common:$me")
		"jarJar"("io.github.llamalad7:mixinextras-forge:$me")
		runtimeOnly("io.github.llamalad7:mixinextras-forge:$me")
	}
}

tasks.withType<JavaCompile>().configureEach {
	if (javaVersion >= 22) options.release = javaVersion
	else {   // java.lang.foreign (video recording) is a preview in Java 21: there, but only "release" builds refuse it
		sourceCompatibility = "$javaVersion"
		targetCompatibility = "$javaVersion"
	}
	options.encoding = "UTF-8"
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "3000"))
	// The plugin compiles with the Java the Minecraft version wants (21 before 26.1); there java.lang.foreign is a
	// preview. Compile with the build's own Java (25) and 21 bytecode instead, as Loom does for Fabric.
	if (javaVersion < 22) javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(25) }
}

java {
	withSourcesJar()
}

// The resource steps shared by every loader: gradle/resources.gradle.kts.
// "java" is the mixin list's compatibility level: Forge comes with Mixin 0.8.7, which knows levels up to JAVA_21.
extra["pm.props"] = mapOf("version" to "${sc.properties["mod.version"]}", "minecraft" to "${sc.properties["mod.mc_compat"]}",
	"java" to "${minOf(javaVersion, 21)}", "loader" to sc.properties["deps.forge_min"])   // the lowest build checked to work
extra["pm.meta"] = listOf("META-INF/mods.toml")
extra["pm.newLoot"] = sc.current.parsed >= "26.3"
extra["pm.drop"] = listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")
extra["pm.skip"] = (sc.properties.getOrNull("mixins.skip") ?: "").split(' ').filter { it.isNotEmpty() } + "KeyShareMixin"   // KeyShareMixin: Fabric only from 1.20 on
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

// Forge skips a mod's resources when the mod has no pack.mcmeta ("Missing metadata in pack mod:realcamera": no post
// effects, no textures). The range covers the version's resource and data pack formats (SharedConstants
// RESOURCE_PACK_FORMAT_MAJOR / DATA_PACK_FORMAT_MAJOR, read from each version's sources).
val packFormats = mapOf("1.21.4" to (46 to 61), "1.21.8" to (64 to 81), "1.21.10" to (69 to 88), "1.21.11" to (75 to 94), "26.1.2" to (84 to 101), "26.2" to (88 to 107), "26.3" to (97 to 121), "26.4" to (104 to 129))
// 1.21.9 .. 1.21.11: no range may span both (PackFormat.validateNewFormat: below 82 a data pack must have supported_formats, above 64 a
// resource pack must not), and a wrong one is an ERROR in the log: only the data format, as in Forge's own jar.
val packFormat = (packFormats[sc.current.version] ?: error("pack formats for ${sc.current.version} not looked up yet"))
	.let { if (sc.current.parsed >= "1.21.9" && it.first < 82) it.second to it.second else it }
val packMeta = layout.buildDirectory.dir("generated/packmeta")
val writePackMeta = tasks.register("writePackMeta") {
	inputs.property("formats", "${packFormat.first}-${packFormat.second}")
	outputs.dir(packMeta)
	doLast {
		// min_format / max_format from 1.21.9; before that one pack_format and a supported_formats range
		val range = if (sc.current.parsed >= "1.21.9") "\"min_format\": ${packFormat.first},\n\t\t\"max_format\": ${packFormat.second}"
			else "\"pack_format\": ${packFormat.first},\n\t\t\"supported_formats\": [${packFormat.first}, ${packFormat.second}]"
		packMeta.get().file("pack.mcmeta").asFile.apply { parentFile.mkdirs() }.writeText(
			"{\n\t\"pack\": {\n\t\t\"description\": \"Realistic Digital Camera\",\n\t\t$range\n\t}\n}\n")
	}
}
tasks.named<ProcessResources>("processResources") { from(writePackMeta) }

tasks.withType<Jar>().configureEach {
	from(rootProject.file("LICENSE")) { rename { "${it}_realcamera" } }
	// Forge finds a mod's mixins in its jar's manifest (mods.toml has no list of them on Forge)
	manifest { attributes("MixinConfigs" to "realcamera.mixins.json,realcamera.client.mixins.json") }
}

// Background test client (never part of the shipped jar), as build.neoforge.gradle.kts: the test sources run as a
// second mod (realcamera_test) on our test harness; run folder build/run/clientGameTest as Fabric's.
apply(from = rootProject.file("gradle/testrun.gradle.kts"))
val gametest = sourceSets.create("gametest") {
	java.exclude("**/test/RdcClientTest.java")   // 26.2 Fabric's full test
	compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
	runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
}
// ForgeGradle makes a run task per source set that has the Minecraft dependency (run<SourceSet><Run>), with that
// source set's classpath: so the test run is runGametestClient, and Mixin finds the test lists on its classpath.
// (FG7 refuses a second minecraft.dependency, so the gametest configuration extends main's.)
configurations["gametestImplementation"].extendsFrom(configurations.implementation.get())
// Forge finds a dev mod by the mods.toml in a classpath folder and takes only that folder: classes and resources of
// a source set go into one folder (as the FG7 MDK does), or the classes load outside the game's layer.
sourceSets.configureEach {
	val dir = layout.buildDirectory.dir("sourceSets/$name")
	output.setResourcesDir(dir)
	java.destinationDirectory = dir
}
tasks.named<ProcessResources>("processGametestResources") {
	from(writePackMeta)   // the test mod's resources too
	exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
}
minecraft {
	runs {
		// A server without a client, as build.neoforge.gradle.kts's serverCheck (runServerCheck): the name picks Forge's own test server
		register("gameTestServer") {
			workingDir = layout.projectDirectory.dir("build/run/serverCheck")
			args("--mixin.config=realcamera.mixins.json", "--mixin.config=realcamera.client.mixins.json")
			mods {
				register("realcamera") { source(sourceSets.main.get()) }
			}
		}
		// The run takes main class and arguments from Forge's launcher metadata (runs.json) by its NAME, so it is
		// "client"; runClientGameTest (the name tools/bgtest.sh runs on every loader) starts its gametest form.
		register("client") {
			workingDir = layout.projectDirectory.dir("build/run/clientGameTest")
			// in a dev run the mixin lists come from here (a jar's come from its manifest)
			args("--mixin.config=realcamera.mixins.json", "--mixin.config=realcamera.client.mixins.json", "--mixin.config=realcamera-harness.mixins.json",
				"--mixin.config=realcamera-test.mixins.json", "--username", "Player0")
			// no calls to Mojang's online services (26.4's friends / presence signaling got a 401 with the dev account):
			// the game's own offline developer mode, an option from 1.21.10 on
			if (sc.current.parsed >= "1.21.10") args("--offlineDeveloperMode")
			systemProperty("pm.harness", "1")
			jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")   // the test lines are read as UTF-8, as NeoForge runs write them
			jvmArgs("-javaagent:${extra["pm.agentJar"]}")
			mods {
				register("realcamera") { source(sourceSets.main.get()) }
				register("realcamera_test") { source(gametest) }
			}
		}
	}
}
// Forge's own early loading window stays off (it would show before the game's hidden one): FML reads that only
// from config/fml.toml in the run folder (FMLConfig, earlyWindowControl; no system property).
tasks.register("runClientGameTest") {
	group = "forgegradle runs"
	dependsOn("runGametestClient")
}
tasks.register("runServerCheck") {
	group = "forgegradle runs"
	dependsOn("runGameTestServer")
}
tasks.matching { it.name == "runGameTestServer" }.configureEach { doFirst { file("build/run/serverCheck").mkdirs() } }
tasks.matching { it.name == "runGametestClient" }.configureEach {
	dependsOn("pmAgentJar")
	doFirst {
		val f = file("build/run/clientGameTest/config/fml.toml")
		f.parentFile.mkdirs()
		val keys = mapOf("earlyWindowControl" to "false", "versionCheck" to "false")   // no window, nothing asked from the net
		val lines = if (f.exists()) f.readLines().filter { l -> keys.keys.none { l.trimStart().startsWith(it) } } else listOf()
		f.writeText((lines + keys.map { "${it.key} = ${it.value}" }).joinToString("\n") + "\n")
	}
}

// PM_JAVA=<java folder>: the test client runs on that Java (what players of the version have).
System.getenv("PM_JAVA")?.takeIf { it.isNotEmpty() }?.let { home ->
	// ForgeGradle 7 also sets a toolchain launcher, and Gradle refuses a run that has both: the launcher goes.
	// (it is final once the task runs: cleared when the task graph is ready)
	tasks.withType<JavaExec>().configureEach { setExecutable("$home/bin/java.exe") }
	gradle.taskGraph.whenReady {
		allTasks.filterIsInstance<JavaExec>().filter { it.project == project }   // the graph holds every version's tasks
			.forEach { t -> t.javaLauncher.set(null as JavaLauncher?); t.setExecutable("$home/bin/java.exe") }
	}
}

// Every version's jar in build/libs/<mod version>.
tasks.register<Copy>("collect") {
	from(tasks.named<Jar>(if (sc.properties.getOrNull("deps.mixinextras") != null) "jarJar" else "jar").flatMap { it.archiveFile })
	into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
}

// The test mod as a jar of its own, for the release jar in a real install (tools/realtest.sh). Never shipped.
tasks.register<Jar>("testModJar") {
	from(gametest.output)
	archiveBaseName = "rdctest"
	destinationDirectory = layout.buildDirectory.dir("testmod")
	manifest { attributes("MixinConfigs" to "realcamera-harness.mixins.json,realcamera-test.mixins.json") }
}
