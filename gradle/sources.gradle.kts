// Which sources a Minecraft version leaves out, for every loader (applied by build.<loader>.gradle.kts, which sets pm.mc first).
val pmMc = extra["pm.mc"] as String
fun since(v: String): Boolean {
	fun n(s: String) = s.split('.').map { it.toInt() } + listOf(0, 0)
	val (a, b) = n(pmMc) to n(v)
	return compareValuesBy(a, b, { it[0] }, { it[1] }, { it[2] }) >= 0
}
val pmMain = the<SourceSetContainer>()["main"]
fun leaveOut(vararg files: String) = pmMain.java.exclude(*files)

// Photomode's OpenGL stand-ins for the GPU layer (Minecraft before 1.21.5) and the other stand-ins: see Photomode's
// docs/porting-notes.md.
if (since("1.21.5")) leaveOut("com/itsthejimjam/realcamera/legacy/**")
if (since("1.21.9")) leaveOut("com/itsthejimjam/realcamera/oldinput/**")   // the game's input events, stood in before 1.21.9
if (!since("1.21.9")) leaveOut("com/itsthejimjam/realcamera/client/TripodBlockEntityRenderer.java", "com/itsthejimjam/realcamera/client/TripodRenderState.java")   // OldTripodRenderer draws it there
if (since("1.21.2")) leaveOut("com/itsthejimjam/realcamera/menu/MenuSlots.java")   // the game has addStandardInventorySlots
if (!since("1.21.2")) leaveOut("com/itsthejimjam/realcamera/client/mixin/PrintPreviewMixin.java")   // Fabric's render event there (PhotoModeClient)
if (!since("1.21.4")) leaveOut("com/itsthejimjam/realcamera/client/mixin/ItemLayerAccessor.java", "com/itsthejimjam/realcamera/client/mixin/ItemLayersAccessor.java", "com/itsthejimjam/realcamera/client/mixin/SpecialModelRenderersAccessor.java")   // no item render states or special models
if (since("1.20")) leaveOut("com/itsthejimjam/realcamera/legacy/GuiGraphics.java")
if (!since("1.20.2")) leaveOut("com/itsthejimjam/realcamera/mixin/ShapedRecipeAccessor.java")   // no recipe pattern; CardRecipe copies through the getters
if (since("1.20.5")) leaveOut("com/itsthejimjam/realcamera/legacy/foreign/**")
if (since("1.19.4")) leaveOut("com/itsthejimjam/realcamera/legacy/PropItem.java")
if (since("1.19.3")) leaveOut("com/itsthejimjam/realcamera/legacy/BuiltInRegistries.java", "com/itsthejimjam/realcamera/legacy/Registries.java", "com/itsthejimjam/realcamera/legacy/Joml.java", "com/itsthejimjam/realcamera/legacy/DataValue.java")
