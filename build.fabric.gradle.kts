plugins {
	id("dev.kikugie.loom-back-compat")   // the right Loom for the Minecraft version
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-fabric"

val javaVersion = if (sc.current.parsed >= "26.1") 25 else if (sc.current.parsed >= "1.20.5") 21 else 17

// As Photomode: Loom reads the Java it plans for from this property before 1.20.2 (the launcher gives those Java 17).
if (sc.current.parsed < "1.20.2") extra["fabric.loom.runtimeJavaCompatibilityVersion"] = "17"

repositories {
	// Cloth Config (config-screen builder) and Mod Menu (the "Configure" button).
	maven("https://maven.shedaniel.me/")
	maven("https://maven.terraformersmc.com/releases/")
	// JEI (the Camera Workbench recipe category).
	maven("https://api.modrinth.com/maven")
}

// The optional integrations, per version (stonecutter.properties.toml deps.cloth / deps.modmenu / deps.jei): compiled
// against, only suggested at ship time (fabric.mod.json). A version without one leaves its source out.
val cloth = sc.properties.getOrNull("deps.cloth")
val modmenu = sc.properties.getOrNull("deps.modmenu")
val jei = sc.properties.getOrNull("deps.jei")

dependencies {
	minecraft("com.mojang:minecraft:${sc.current.version}")
	loomx.applyMojangMappings()
	modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
	if (cloth != null) modCompileOnly("me.shedaniel.cloth:cloth-config-fabric:$cloth") { exclude(group = "net.fabricmc.fabric-api") }
	if (modmenu != null) modCompileOnly("com.terraformersmc:modmenu:$modmenu") { isTransitive = false }
	if (jei != null) modCompileOnly("maven.modrinth:jei:$jei") { isTransitive = false }
	// Before 1.19.3 the game does not ship JOML: the mod brings the version 1.19.3 ships.
	if (sc.current.parsed < "1.19.3") {
		implementation("org.joml:joml:1.10.5")
		include("org.joml:joml:1.10.5")
	}
}

if (cloth == null || modmenu == null) sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/config/ModMenuIntegration.java", "com/itsthejimjam/realcamera/client/config/PhotoConfigScreen.java") }
if (jei == null) sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/jei/**") }

java {
	withSourcesJar()
}

// Photomode's OpenGL stand-ins for the GPU layer (Minecraft before 1.21.5) and the other stand-ins: see Photomode's
// docs/porting-notes.md.
if (sc.current.parsed >= "1.21.5") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/legacy/**") }
if (sc.current.parsed >= "1.21.9") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/oldinput/**") }   // the game's input events, stood in before 1.21.9
if (sc.current.parsed < "1.21.9") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/TripodBlockEntityRenderer.java", "com/itsthejimjam/realcamera/client/TripodRenderState.java") }   // OldTripodRenderer draws it there
if (sc.current.parsed >= "1.21.2") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/menu/MenuSlots.java") }   // the game has addStandardInventorySlots
if (sc.current.parsed < "1.21.2") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/mixin/PrintPreviewMixin.java") }   // Fabric's render event there (PhotoModeClient)
if (sc.current.parsed < "1.21.4") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/client/mixin/ItemLayerAccessor.java", "com/itsthejimjam/realcamera/client/mixin/ItemLayersAccessor.java", "com/itsthejimjam/realcamera/client/mixin/SpecialModelRenderersAccessor.java") }   // no item render states or special models
if (sc.current.parsed >= "1.20") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/legacy/GuiGraphics.java") }
if (sc.current.parsed < "1.20.2") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/mixin/ShapedRecipeAccessor.java") }   // no recipe pattern; CardRecipe copies through the getters
if (sc.current.parsed >= "1.20.5") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/legacy/foreign/**") }
if (sc.current.parsed >= "1.19.4") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/legacy/PropItem.java") }
if (sc.current.parsed >= "1.19.3") sourceSets.main { java.exclude("com/itsthejimjam/realcamera/legacy/BuiltInRegistries.java", "com/itsthejimjam/realcamera/legacy/Registries.java", "com/itsthejimjam/realcamera/legacy/Joml.java", "com/itsthejimjam/realcamera/legacy/DataValue.java") }

tasks.withType<JavaCompile>().configureEach {
	// "release" checks every call against that Java's own library (a Java 21 List.reversed() crashed 1.20.1, which runs on 17)
	if (javaVersion >= 22 || javaVersion == 17 || providers.gradleProperty("checkrelease").isPresent) options.release = javaVersion   // -Pcheckrelease: the Java 21 versions too (the foreign API then fails as a preview: only other errors count)
	else {   // java.lang.foreign is a preview in Java 21: there, but only "release" builds refuse it
		sourceCompatibility = "$javaVersion"
		targetCompatibility = "$javaVersion"
	}
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "3000"))
}

// The resource steps shared by every loader: gradle/resources.gradle.kts (Photomode's).
extra["pm.props"] = mapOf("version" to "${sc.properties["mod.version"]}", "minecraft" to "${sc.properties["mod.mc_compat"]}", "java" to "$javaVersion")
extra["pm.meta"] = listOf("fabric.mod.json")
extra["pm.drop"] = listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml")
extra["pm.skip"] = (sc.properties.getOrNull("mixins.skip") ?: "").split(' ').filter { it.isNotEmpty() }
extra["pm.oldDepth"] = sc.current.parsed < "26.2"
extra["pm.triangle"] = sc.current.parsed >= "26.4"
extra["pm.legacyPost"] = sc.current.parsed < "1.21.5"
extra["pm.postQuad"] = sc.current.parsed >= "1.21.5" && sc.current.parsed < "1.21.10"
extra["pm.spirv"] = sc.current.parsed >= "26.3"
extra["pm.oldItemModels"] = sc.current.parsed < "1.21.4"
extra["pm.oldIngredients"] = sc.current.parsed < "1.21.2"
extra["pm.oldDataFolders"] = sc.current.parsed < "1.21"
extra["pm.oldResult"] = sc.current.parsed < "1.20.5"
apply(from = rootProject.file("gradle/resources.gradle.kts"))

tasks.withType<Jar>().configureEach {
	from(rootProject.file("LICENSE")) { rename { "${it}_realcamera" } }
}

// Every version's jar in build/libs/<mod version>.
tasks.register<Copy>("collect") {
	from(loomx.modJar.flatMap { it.archiveFile })
	into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
}

// Background test client (never part of the shipped jar), as Photomode: Fabric's client game test API from 1.21.4, our copy of it
// (src/gametest/.../test/harness, copied from Photomode) before that or with PM_HARNESS set. bash tools/bgtest.sh with PM_MC=<ver>-fabric.
// The test: RdcSmokeTest on every version; RDC_FULL=1 on 26.2 runs the full 26.2 test (RdcClientTest) instead.
val harness = System.getenv("PM_HARNESS") != null || sc.current.parsed < "1.21.4"
val fullTest = System.getenv("RDC_FULL") != null && sc.current.version == "26.2"
fabricApi {
	configureTests {
		createSourceSet = true
		modId = "realcamera-test"
		enableGameTests = false
		enableClientGameTests = true
		eula = true
		clearRunDirectory = false
	}
}
apply(from = rootProject.file("gradle/testrun.gradle.kts"))
loom.runs.configureEach {
	property("fabric.noGui", "true")   // never a window, not the loader's error window either
	vmArg("-javaagent:${extra["pm.agentJar"]}")
}
if (!fullTest) sourceSets.matching { it.name == "gametest" }.configureEach { java.exclude("**/test/RdcClientTest.java") }
if (harness) {
	afterEvaluate {
		loom.runs.named("clientGameTest") {
			val props = systemProperties.get().filterKeys { !it.startsWith("fabric.client.gametest") }
			systemProperties.set(props + ("pm.harness" to "1"))
		}
	}
	if (sc.current.isActive) {
		val copy = tasks.register<Sync>("harnessSources") {
			from(rootProject.file("src/gametest/java"))
			into(layout.buildDirectory.dir("generated/harness/gametest/java"))
			if (!fullTest) exclude("**/test/RdcClientTest.java")
			filter { it.replace("net.fabricmc.fabric.api.client.gametest.v1", "com.itsthejimjam.realcamera.test.harness") }
		}
		sourceSets.matching { it.name == "gametest" }.configureEach { java.setSrcDirs(listOf(copy.map { it.destinationDir })) }
		tasks.matching { it.name == "compileGametestJava" }.configureEach { dependsOn(copy) }
	}
} else {
	sourceSets.matching { it.name == "gametest" }.configureEach { java.exclude("**/test/harness/**") }
}
tasks.matching { it.name == "processGametestResources" }.configureEach {
	inputs.property("pmHarness", harness)
	inputs.property("rdcFull", fullTest)
	(this as ProcessResources).filesMatching("fabric.mod.json") { filter { line -> if (!harness && "realcamera-harness" in line) "" else if (fullTest) line.replace("test.RdcSmokeTest", "test.RdcClientTest") else line } }
}
// PM_JAVA=<java folder>: the test client runs on that Java (what players of the version have: 17 before 1.20.5), as Photomode.
System.getenv("PM_JAVA")?.let { home -> tasks.withType<JavaExec>().configureEach { setExecutable("$home/bin/java.exe") } }
