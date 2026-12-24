// The resource steps every loader's jar goes through (applied by build.<loader>.gradle.kts, which sets these first):
//   pm.props    values put into the metadata and mixin files (version, minecraft, java, ...)
//   pm.meta     this loader's metadata file(s); pm.drop = the other loaders' (left out of the jar)
//   pm.skip     mixins this version has no use for (stonecutter.properties.toml, mixins.skip)
//   pm.oldDepth / pm.triangle / pm.spirv   the shader switches below (true / false, from the Minecraft version)
//   pm.postQuad (optional, false when not set)
//   pm.legacyPost (optional, false when not set): before 1.21.5 the chains go to assets/photomode/pm_post_effect
@Suppress("UNCHECKED_CAST")
val pmProps = extra["pm.props"] as Map<String, String>
@Suppress("UNCHECKED_CAST")
val pmMeta = extra["pm.meta"] as List<String>
@Suppress("UNCHECKED_CAST")
val pmDrop = extra["pm.drop"] as List<String>
@Suppress("UNCHECKED_CAST")
val pmSkip = extra["pm.skip"] as List<String>
val pmOldDepth = extra["pm.oldDepth"] as Boolean
val pmTriangle = extra["pm.triangle"] as Boolean
val pmSpirv = extra["pm.spirv"] as Boolean
val pmPostQuad = (extra.properties["pm.postQuad"] as Boolean?) ?: false
val pmLegacyPost = (extra.properties["pm.legacyPost"] as Boolean?) ?: false
val pmOldItemModels = (extra.properties["pm.oldItemModels"] as Boolean?) ?: false
val pmOldIngredients = (extra.properties["pm.oldIngredients"] as Boolean?) ?: false
val pmOldDataFolders = (extra.properties["pm.oldDataFolders"] as Boolean?) ?: false
val pmNewLoot = (extra.properties["pm.newLoot"] as Boolean?) ?: false
val pmOldResult = (extra.properties["pm.oldResult"] as Boolean?) ?: false

// Before 1.21.4 there are no item model definitions (assets/*/items): the camera body picks its lens model by an override on
// a custom_model_data number (the place of the lens's case in items/camera_body.json, from 1; PhotoMode.LENS_MODELS has the
// same order), and a print with a photo turns into print_photo, drawn by PrintItemRenderer through Fabric's builtin renderer.
val pmLensCases: List<String> = Regex("\"when\": \"([a-z0-9_]+)\"")
	.findAll(rootProject.file("src/main/resources/assets/realcamera/items/camera_body.json").readText()).map { it.groupValues[1] }.toList()
fun pmOverrides(entries: List<Pair<String, String>>) =
	"  ,\"overrides\": [\n" + entries.joinToString(",\n") { (predicate, model) ->
		"    { \"predicate\": { $predicate }, \"model\": \"$model\" }" } + "\n  ]\n}"

tasks.named<ProcessResources>("processResources") {
	inputs.properties(pmProps)
	exclude(pmDrop)
	filesMatching(pmMeta + "*.mixins.json") { expand(pmProps) }
	// Mixins this version has no use for.
	inputs.property("skip", pmSkip.joinToString())
	filesMatching("realcamera*.mixins.json") { filter { line -> if (pmSkip.any { "\"$it\"" in line }) "" else line } }
	// Before 26.2 the game's depth runs as a shader pack's: the same switch the shader-pack versions of these files set.
	inputs.property("oldDepth", pmOldDepth)
	if (pmOldDepth) filesMatching(listOf("**/post/dof.fsh", "**/post/weather.fsh")) {
		filter { line -> if (line.startsWith("#moj_import")) "#define REALCAMERA_SHADERPACK_DEPTH\n$line" else line }
	}
	// The game's full-screen vertex shader got another name in 26.4.
	inputs.property("triangle", pmTriangle)
	if (pmTriangle) filesMatching("**/post_effect/*.json") { filter { line -> line.replace("core/screenquad", "core/screentriangle") } }
	// 1.21.5 .. 1.21.9 (1.21.8 checked) have it as post/screenquad (a quad, with the SamplerInfo block PostPass fills in).
	inputs.property("postQuad", pmPostQuad)
	// the probe's own vertex shader there (shaders/post/probequad.vsh says why); before the line below, which would
	// otherwise turn it into post/screenquad
	if (pmPostQuad) filesMatching("**/post_effect/afprobe.json") { filter { line -> line.replace("minecraft:core/screenquad", "realcamera:post/probequad") } }
	if (pmPostQuad) filesMatching("**/post_effect/*.json") { filter { line -> line.replace("minecraft:core/screenquad", "minecraft:post/screenquad") } }
	// 26.3 compiles shaders through SPIR-V: "#include", and what goes in and out is numbered.
	inputs.property("spirv", pmSpirv)
	if (pmSpirv) filesMatching(listOf("**/*.fsh", "**/*.glsl")) {
		filter { line -> when {
			line.startsWith("#version 330") -> "$line\n#extension GL_ARB_separate_shader_objects : require"
			line.startsWith("#moj_import") -> line.replace("#moj_import", "#include")
			line == "in vec2 texCoord;" || line == "out vec4 fragColor;" -> "layout(location = 0) $line"
			else -> line
		} }
	}
	// Before 1.21.5 the chains are run by our own loader (legacy/PostChain). 1.21.2 .. 1.21.4 read every
	// assets/*/post_effect file in their own (older) format and log an ERROR for each of ours: a folder the game
	// doesn't scan keeps them out of its sight.
	inputs.property("legacyPost", pmLegacyPost)
	if (pmLegacyPost) filesMatching("assets/realcamera/post_effect/**") { path = path.replace("/post_effect/", "/pm_post_effect/") }
	if (pmLegacyPost) includeEmptyDirs = false
	inputs.property("oldItemModels", pmOldItemModels)
	if (pmOldItemModels) {
		exclude("assets/realcamera/items/**")
		// the pretty-printed files end with a lone "}" line: the overrides go in front of it
		val lens = pmOverrides(pmLensCases.mapIndexed { i, c -> "\"custom_model_data\": ${i + 1}" to "realcamera:item/camera_body_$c" })
		filesMatching("assets/realcamera/models/item/camera_body.json") { filter { line -> if (line == "}") lens else line } }
		val print = pmOverrides(listOf("\"realcamera:printed\": 1" to "realcamera:item/print_photo"))
		filesMatching("assets/realcamera/models/item/print.json") { filter { line -> if (line == "}") print else line } }
	} else {
		exclude("assets/realcamera/models/item/print_photo.json")
	}
	// Before 1.20.5 a crafted item is {"item": id, "count": n}, not {"id": id}.
	inputs.property("oldResult", pmOldResult)
	if (pmOldResult) filesMatching("data/realcamera/recipe/*.json") { filter { line -> line.replace("\"id\": ", "\"item\": ") } }
	// From 26.3 a loot table has one "condition" with a "type" instead of the "conditions" list, and the block state check has
	// another name (the game's own oak_door.json). The old form is ignored without a word: tripods dropped twice.
	inputs.property("newLoot", pmNewLoot)
	if (pmNewLoot) filesMatching("data/realcamera/loot_table/**") {
		filter { line -> line
			.replace(Regex("\"conditions\": \\[\\{\"condition\": (.*)\\}\\]"), "\"condition\": {\"type\": $1}")
			.replace("minecraft:block_state_property\", \"block\":", "minecraft:match_block\", \"blocks\":").replace("\"properties\":", "\"state\":") }
	}
	// Before 1.21 the data folders have plural names.
	inputs.property("oldDataFolders", pmOldDataFolders)
	if (pmOldDataFolders) {
		filesMatching("data/realcamera/recipe/**") { path = path.replace("/recipe/", "/recipes/") }
		filesMatching("data/realcamera/loot_table/**") { path = path.replace("/loot_table/", "/loot_tables/") }
		filesMatching("data/minecraft/tags/block/**") { path = path.replace("/tags/block/", "/tags/blocks/") }
		filesMatching("data/realcamera/advancement/**") { path = path.replace("/advancement/", "/advancements/") }
		includeEmptyDirs = false
	}
	// Before 1.21.2 a recipe's ingredient is {"item": id} or {"tag": id}, not the bare id or "#tag".
	inputs.property("oldIngredients", pmOldIngredients)
	if (pmOldIngredients) filesMatching("data/realcamera/recipe/*.json") {
		val key = Regex("^(\\s*\"[^\"]\": )\"(#?)([^\"]+)\"(,?)$")
		filter { line -> key.matchEntire(line)?.let { m ->
			val (head, tag, id, comma) = m.destructured
			"$head{ \"${if (tag.isEmpty()) "item" else "tag"}\": \"$id\" }$comma"
		} ?: line }
	}
}
