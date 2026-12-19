// Test-run pieces shared by the Fabric, NeoForge and Forge builds (applied by build.<loader>.gradle.kts):
// the agent that keeps the loader's own error windows shut (src/testagent, never in the shipped jar).
val pmAgentAsm = configurations.create("pmAgentAsm")
dependencies { add("pmAgentAsm", "org.ow2.asm:asm:9.9.1") }
val pmAgentClasses = tasks.register<JavaCompile>("pmAgentCompile") {
	source(rootProject.file("src/testagent/java"))
	classpath = pmAgentAsm
	destinationDirectory = layout.buildDirectory.dir("pmagent/classes")
	options.release = 17
}
val pmAgentJar = tasks.register<Jar>("pmAgentJar") {
	from(pmAgentClasses)
	destinationDirectory = layout.buildDirectory.dir("pmagent")
	archiveFileName = "pm-nodialogs.jar"
	manifest { attributes("Premain-Class" to "com.itsthejimjam.realcamera.testagent.NoDialogs") }
}
extra["pm.agentJar"] = layout.buildDirectory.file("pmagent/pm-nodialogs.jar").get().asFile
tasks.matching { it.name == "runClientGameTest" }.configureEach { dependsOn(pmAgentJar) }
