stonecutter active "26.2-fabric"

stonecutter parameters {
	val (version, loader) = current.project.split('-', limit = 2)
	properties { tags(version, loader) }
	constants { match(loader, "fabric", "neoforge", "forge") }
	// The client test code is written against Fabric's client game test API; where that API is missing (NeoForge, old
	// Fabric) or the harness is asked for (env PM_HARNESS), our own copy of it is used (src/gametest/.../harness).
	val fabric = loader == "fabric"
	val harness = loader != "fabric" || current.parsed < "1.21.4" || System.getenv("PM_HARNESS") != null
	// Renamed things with nothing else different: 26.2's name <-> the older one.
	replacements {
		// Fabric API's messages: before 1.20.5 on its buffer channels (legacy/net), on NeoForge and Forge on their own (net/).
		string(fabric && current.parsed < "1.20.5") {
			replace("import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;", "import com.itsthejimjam.realcamera.legacy.net.PayloadTypeRegistry;")
			replace("import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;", "import com.itsthejimjam.realcamera.legacy.net.ServerPlayNetworking;")
			replace("import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;", "import com.itsthejimjam.realcamera.legacy.net.ClientPlayNetworking;")
		}
		string(!fabric) {
			replace("import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;", "import com.itsthejimjam.realcamera.net.PayloadTypeRegistry;")
			replace("import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;", "import com.itsthejimjam.realcamera.net.ServerPlayNetworking;")
			replace("import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;", "import com.itsthejimjam.realcamera.net.ClientPlayNetworking;")
		}
		string(harness) { replace("net.fabricmc.fabric.api.client.gametest.v1", "com.itsthejimjam.realcamera.test.harness") }
		string(current.parsed < "26.2") { replace("world.entity.EntityTypes.", "world.entity.EntityType.") }
		string(current.parsed >= "26.3") {
			replace("com.mojang.blaze3d.GpuFormat", "com.mojang.renderpearl.api.GpuFormat")
			replace("com/mojang/blaze3d/GpuFormat", "com/mojang/renderpearl/api/GpuFormat")
			replace("com.mojang.blaze3d.buffers.Gpu", "com.mojang.renderpearl.api.buffers.Gpu")
			replace("com/mojang/blaze3d/buffers/Gpu", "com/mojang/renderpearl/api/buffers/Gpu")
			replace("com.mojang.blaze3d.opengl.", "com.mojang.renderpearl.backend.opengl.")
			replace("com/mojang/blaze3d/opengl/", "com/mojang/renderpearl/backend/opengl/")
			replace("com.mojang.blaze3d.pipeline.ColorTargetState", "com.mojang.renderpearl.api.pipeline.ColorTargetState")
			replace("com/mojang/blaze3d/pipeline/ColorTargetState", "com/mojang/renderpearl/api/pipeline/ColorTargetState")
			replace("com.mojang.blaze3d.pipeline.DepthStencilState", "com.mojang.renderpearl.api.pipeline.DepthStencilState")
			replace("com/mojang/blaze3d/pipeline/DepthStencilState", "com/mojang/renderpearl/api/pipeline/DepthStencilState")
			replace("com.mojang.blaze3d.systems.GpuQueryPool", "com.mojang.renderpearl.api.commands.GpuQueryPool")
			replace("com/mojang/blaze3d/systems/GpuQueryPool", "com/mojang/renderpearl/api/commands/GpuQueryPool")
			replace("com.mojang.blaze3d.textures.", "com.mojang.renderpearl.api.textures.")
			replace("com/mojang/blaze3d/textures/", "com/mojang/renderpearl/api/textures/")
			replace("com/mojang/blaze3d/systems/GpuSurface", "com/mojang/renderpearl/api/device/GpuSurface")
			replace("com/mojang/blaze3d/systems/CommandEncoder", "com/mojang/renderpearl/api/commands/CommandEncoder")
			replace("org.lwjgl.glfw.GLFW", "com.itsthejimjam.realcamera.client.GLFW")
			// realcamera's own (HdrCapture, tripod and print renderers)
			replace("com.mojang.blaze3d.PrimitiveTopology", "com.mojang.renderpearl.api.pipeline.PrimitiveTopology")
			replace("com.mojang.blaze3d.pipeline.BindGroupLayout", "com.mojang.renderpearl.api.pipeline.BindGroupLayout")
			replace("com.mojang.blaze3d.shaders.UniformType", "com.mojang.renderpearl.api.pipeline.UniformType")
			replace("com.mojang.blaze3d.systems.RenderPass;", "com.mojang.renderpearl.api.commands.RenderPass;")
			replace("pose.mulPose(Axis.", "pose.rotate(Axis.")
		}
		string(current.parsed >= "26.3" && current.parsed < "26.4") {
			replace("com.mojang.blaze3d.pipeline.RenderPipeline", "com.mojang.renderpearl.api.pipeline.RenderPipeline")
			replace("com/mojang/blaze3d/pipeline/RenderPipeline", "com/mojang/renderpearl/api/pipeline/RenderPipeline")
		}
		string(current.parsed >= "26.4") {   // realcamera's own (items, menus, HdrCapture)
			replace("import net.minecraft.world.level.block.SoundType;", "import net.minecraft.world.level.block.sounds.BlockSoundSets;")
			replace("SoundType.", "BlockSoundSets.")
			replace("net.minecraft.client.renderer.RenderPipelines;", "net.minecraft.client.renderer.pipeline.RenderPipelines;")
			replace("RenderPipelines.GUI_TEXTURED", "net.minecraft.client.gui.GuiPipeline.TEXTURED")
			replace("RenderPipelines.POST_PROCESSING_SNIPPET", "RenderPipelines.GLOBALS_SNIPPET")
		}
		string(current.parsed < "1.21.11") { replace("Identifier", "ResourceLocation") }
		string(current.parsed < "1.21.5") { replace(".snapTo(", ".moveTo(") ; replace("public void snapTo(", "public void moveTo(") }
		string(current.parsed < "1.21.9") { replace("net.minecraft.client.input.", "com.itsthejimjam.realcamera.oldinput.") }   // stand-ins
		string(current.parsed < "1.21.9") {   // no submit queue: realcamera's prints draw into the buffer source (client/print/Geometry)
			replace("renderer.SubmitNodeCollector;", "renderer.MultiBufferSource;")
			replace("SubmitNodeCollector out", "MultiBufferSource out")
			replace("out.submitCustomGeometry(pose, ", "com.itsthejimjam.realcamera.client.print.Geometry.custom(out, pose, ")
			replace(".noCollision()", ".noCollission()")   // the game's own spelling before 1.21.9
		}
		string(current.parsed < "1.21.11") { replace("RenderTypes.entity", "RenderType.entity") }   // realcamera's prints
		string(current.parsed < "1.21") {   // realcamera's recipes: the crafting grid itself is the input before 1.21
			replace("item.crafting.CraftingInput;", "inventory.CraftingContainer;")
			replace("CraftingInput input", "CraftingContainer input")
			replace("Recipe<CraftingInput>", "Recipe<CraftingContainer>")
			replace("input.width()", "input.getWidth()")
			replace("input.height()", "input.getHeight()")
			replace("input.items()", "input.getItems()")
			replace("input.size()", "input.getContainerSize()")
		}
		string(current.parsed < "1.21.2") {   // realcamera's own
			replace("ITEM.getValue(", "ITEM.get(")
			replace("net.minecraft.client.player.ClientInput", "net.minecraft.client.player.Input")
			replace("addStandardInventorySlots(", "com.itsthejimjam.realcamera.menu.MenuSlots.inventory(this::addSlot, ")
			replace("serverLevel.recipeAccess()", "serverLevel.getRecipeManager()")
		}
		string(current.parsed < "1.21.11") {   // Util moved in 1.21.11
			replace("net.minecraft.util.Util.", "net.minecraft.Util.")
			replace("net.minecraft.util.Util;", "net.minecraft.Util;")
		}
		// Before 1.21.5 there is no GPU layer (before 1.21.2 no frame graph or new post chain either): the mod's own OpenGL stand-ins
		// (src/main/java/.../legacy, compiled only for those versions) take the same names, frame graph included. See docs/porting-notes.md.
		string(current.parsed < "1.21.5") {
			replace("com.mojang.blaze3d.textures.", "com.itsthejimjam.realcamera.legacy.")
			replace("com.mojang.blaze3d.buffers.Std140Builder", "com.itsthejimjam.realcamera.legacy.Std140Builder")
			replace("com.mojang.blaze3d.buffers.Gpu", "com.itsthejimjam.realcamera.legacy.Gpu")   // (26.3's key too: the longest key wins)
			replace("com.mojang.blaze3d.GpuFormat", "com.itsthejimjam.realcamera.legacy.GpuFormat")
			replace("com.mojang.blaze3d.framegraph.", "com.itsthejimjam.realcamera.legacy.")
			replace("com.mojang.blaze3d.resource.", "com.itsthejimjam.realcamera.legacy.")
			replace("com.mojang.blaze3d.systems.GpuQuery", "com.itsthejimjam.realcamera.legacy.GpuQuery")
			replace("RenderSystem.getDevice()", "com.itsthejimjam.realcamera.legacy.GpuDevice.get()")
			replace("net.minecraft.client.renderer.PostChain;", "com.itsthejimjam.realcamera.legacy.PostChain;")
			replace("net.minecraft.client.renderer.PostPass;", "com.itsthejimjam.realcamera.legacy.PostPass;")
			replace("net.minecraft.client.renderer.LevelTargetBundle", "com.itsthejimjam.realcamera.legacy.LevelTargetBundle")
			replace("com.mojang.blaze3d.opengl.", "com.itsthejimjam.realcamera.legacy.")   // (only GlTexture is used)
			replace("realcamera.client.mixin.PostChainAccessor", "realcamera.legacy.PostChainAccessor")   // (a mixin package class is never loaded as a plain one)
			replace("realcamera.client.mixin.PostPassAccessor", "realcamera.legacy.PostPassAccessor")
		}
		// (the longest key wins even in a group that is off: the keys below need their 1.21 .. 1.21.10 form too)
		string(current.parsed >= "1.21" && current.parsed < "1.21.11") {
			replace("Identifier.fromNamespaceAndPath(", "ResourceLocation.fromNamespaceAndPath(")
			replace("Identifier.withDefaultNamespace(", "ResourceLocation.withDefaultNamespace(")
			replace("Identifier.parse(", "ResourceLocation.parse(")
		}
		// (a value must never appear in the sources: with the group off, stonecutter turns it back into the key)
		// Before 1.20.2 a skin was a texture and a model name (legacy/PlayerSkin.java).
		string(current.parsed < "1.20.2") {
			replace("net.minecraft.client.resources.PlayerSkin", "com.itsthejimjam.realcamera.legacy.PlayerSkin")
			replace("super.getSkin()", "new com.itsthejimjam.realcamera.legacy.PlayerSkin(super.getSkinTextureLocation(), super.getModelName())")
			// recipes knew their own names and were read from JSON (legacy/RecipeHolder, legacy/LegacyIngredient, Recipes)
			replace("net.minecraft.world.item.crafting.RecipeHolder", "com.itsthejimjam.realcamera.legacy.RecipeHolder")
			replace("Ingredient.CODEC", "com.itsthejimjam.realcamera.legacy.LegacyIngredient.CODEC")
		}
		// Before 1.20.3 there is no tick rate manager: legacy/TickRateManager.java stands in for it.
		string(current.parsed < "1.20.3") {
			// (the Legacy*TickMixin files write "PmTickRate.": the package name must not stand in the sources, see above)
			replace("PmTickRate.", "com.itsthejimjam.realcamera.legacy.TickRateManager.")
			replace("server.tickRateManager()", "com.itsthejimjam.realcamera.legacy.TickRateManager.of(server)")
			replace("mc.level.tickRateManager()", "com.itsthejimjam.realcamera.legacy.TickRateManager.of(mc.level)")
			replace("McWorld.level(e).tickRateManager()", "com.itsthejimjam.realcamera.legacy.TickRateManager.of(McWorld.level(e))")
			replace("shownLevel.tickRateManager()", "com.itsthejimjam.realcamera.legacy.TickRateManager.of(shownLevel)")
			replace("sv.tickRateManager()", "com.itsthejimjam.realcamera.legacy.TickRateManager.of(sv)")   // the test code
		}
		// Before 1.20.5 there are no stream codecs: legacy/ByteBufCodecs.java and legacy/RegistryFriendlyByteBuf.java.
		string(current.parsed < "1.20.5") {
			replace("net.minecraft.network.RegistryFriendlyByteBuf", "com.itsthejimjam.realcamera.legacy.RegistryFriendlyByteBuf")
			replace("net.minecraft.network.codec.ByteBufCodecs", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs")
			replace("ItemStack.OPTIONAL_STREAM_CODEC", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs.ITEM")
			replace("ParticleTypes.STREAM_CODEC", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs.PARTICLE")
			// realcamera's messages (legacy/StreamCodec, legacy/CustomPacketPayload, legacy/net: Fabric's buffer channels)
			replace("net.minecraft.network.codec.StreamCodec", "com.itsthejimjam.realcamera.legacy.StreamCodec")
			replace("net.minecraft.core.component.DataComponentType", "com.itsthejimjam.realcamera.legacy.DataComponentType")   // realcamera's item data in NBT (Comp)
			replace("net.minecraft.network.protocol.common.custom.CustomPacketPayload", "com.itsthejimjam.realcamera.legacy.CustomPacketPayload")
			replace("UUIDUtil.STREAM_CODEC", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs.UUID")
			replace("BlockPos.STREAM_CODEC", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs.BLOCK_POS")
			replace("Ingredient.CONTENTS_STREAM_CODEC", "com.itsthejimjam.realcamera.legacy.ByteBufCodecs.INGREDIENT")
			replace(".hasInfiniteMaterials()", ".getAbilities().instabuild")
			replace("net.minecraft.core.HolderLookup.Provider registries", "net.minecraft.core.RegistryAccess registries")   // recipe assemble / result
		}
		// Java 17 (what the launcher gives Minecraft before 1.20.5) has no java.lang.foreign: the video recorder calls
		// Windows through legacy/foreign, stand-ins on the JNA every one of these versions ships
		string(current.parsed < "1.20.5") {
			replace("java.lang.foreign.", "com.itsthejimjam.realcamera.legacy.foreign.")
		}
		// The test code's commands: game rule names before 1.21.11, worn things before equipment NBT (1.21.2 and older)
		string(current.parsed < "1.21.11") {
			replace("gamerule spawn_mobs", "gamerule doMobSpawning")
			replace("gamerule advance_time", "gamerule doDaylightCycle")
			replace("gamerule advance_weather", "gamerule doWeatherCycle")
			replace("gamerule natural_health_regeneration", "gamerule naturalRegeneration")
		}
		string(current.parsed >= "1.20.5" && current.parsed < "1.21.5") {
			replace("""{equipment:{head:{id:\"minecraft:iron_helmet\",count:1}}}""", """{ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",count:1}]}""")
			replace("""equipment:{saddle:{id:\"minecraft:saddle\",count:1}}""", """SaddleItem:{id:\"minecraft:saddle\",count:1}""")
		}
		// one boat entity with a Type before 1.21.2 (oak_boat in 1.21.4, boat + Type in 1.21.1 and older: EntityType read)
		string(current.parsed < "1.21.2") {
			replace("""summon minecraft:oak_boat -8.5 200 -22.5 {""", """summon minecraft:boat -8.5 200 -22.5 {Type:\"oak\",""")
		}
		// a primed TNT's fuse is "Fuse" before 1.20.3 (PrimedTnt: 1.20.1 Fuse, 1.20.4 fuse)
		string(current.parsed < "1.20.3") {
			replace("{fuse:15}", "{Fuse:15s}")
		}
		string(current.parsed < "1.20.5") {
			replace("""{equipment:{head:{id:\"minecraft:iron_helmet\",count:1}}}""", """{ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",Count:1b}]}""")
			replace("""equipment:{saddle:{id:\"minecraft:saddle\",count:1}}""", """SaddleItem:{id:\"minecraft:saddle\",Count:1b}""")
		}
		// Before 1.21 identifiers are made with constructors.
		string(current.parsed < "1.21") {
			replace("Identifier.fromNamespaceAndPath(", "new ResourceLocation(")
			replace("Identifier.withDefaultNamespace(", "new ResourceLocation(")
			replace("Identifier.parse(", "new ResourceLocation(")
			replace("ResourceLocation.fromNamespaceAndPath(", "new ResourceLocation(")
			replace("ResourceLocation.withDefaultNamespace(", "new ResourceLocation(")
			replace("ResourceLocation.parse(", "new ResourceLocation(")
			replace("EquipmentSlot.Type.HUMANOID_ARMOR", "EquipmentSlot.Type.ARMOR")
			replace("\"render(Lnet/minecraft/client/DeltaTracker;Z)V\"", "\"render(FJZ)V\"")   // GameRenderer.render
		}
		// Before 1.20.5 block entities were saved and loaded without the registries.
		string(current.parsed < "1.20.5") {
			replace("be.saveWithFullMetadata(level.registryAccess())", "be.saveWithFullMetadata()")
			replace("be.saveWithFullMetadata(mc.level.registryAccess())", "be.saveWithFullMetadata()")
			replace("BlockEntity.loadStatic(pos, state, nbt, l.registryAccess())", "BlockEntity.loadStatic(pos, state, nbt)")
		}
		// Before 1.20 there is no GuiGraphics (GuiComponent + PoseStack): legacy/GuiGraphics.java stands in for it.
		// (the longest key wins even in a group that is off: 1.20 .. 26.0 need the long key too)
		string(current.parsed < "1.20") { replace("net.minecraft.client.gui.GuiGraphicsExtractor", "com.itsthejimjam.realcamera.legacy.GuiGraphics") }
		string(current.parsed >= "1.20" && current.parsed < "26.1") { replace("net.minecraft.client.gui.GuiGraphicsExtractor", "net.minecraft.client.gui.GuiGraphics") }
		// Before 1.19.3 the registries are fields of Registry: legacy/BuiltInRegistries.java, legacy/Registries.java.
		string(current.parsed < "1.19.3") {
			replace("net.minecraft.core.registries.BuiltInRegistries", "com.itsthejimjam.realcamera.legacy.BuiltInRegistries")
			replace("net.minecraft.core.registries.Registries", "com.itsthejimjam.realcamera.legacy.Registries")
			replace("net.minecraft.network.syncher.SynchedEntityData.DataValue", "com.itsthejimjam.realcamera.legacy.DataValue")
			replace("SynchedEntityData.DataValue", "com.itsthejimjam.realcamera.legacy.DataValue")
			replace("PmJoml.", "com.itsthejimjam.realcamera.legacy.Joml.")   // (as PmTickRate: the package name never stands in the sources)
		}
		// Before 1.19.4 there are no display entities: legacy/PropItem.java (as PmJoml: the full name never stands in the sources).
		string(current.parsed < "1.19.4") { replace("PmPropItem", "com.itsthejimjam.realcamera.legacy.PropItem") }
		string(current.parsed < "1.19.4") {   // realcamera's tripod and print item: display contexts were TransformType
			replace("net.minecraft.world.item.ItemDisplayContext", "net.minecraft.client.renderer.block.model.ItemTransforms")
			replace("ItemDisplayContext", "ItemTransforms.TransformType")
			replace("net.minecraft.world.item.ItemDisplayContext context", "net.minecraft.client.renderer.block.model.ItemTransforms.TransformType context")
		}
		string(current.parsed < "1.19.3") {   // realcamera's renderers and menus
			replace("com.mojang.math.Axis", "com.itsthejimjam.realcamera.legacy.Axis")
			replace("sprite.atlasLocation()", "sprite.atlas().location()")
			replace("slot.setByPlayer(", "slot.set(")
		}
		// Before 1.19 text is made with constructors.
		string(current.parsed < "1.19") {
			replace("Component.literal(", "new net.minecraft.network.chat.TextComponent(")
			replace("Component.translatable(", "new net.minecraft.network.chat.TranslatableComponent(")
			replace("net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(42L)", "java.util.Random random = new java.util.Random(42L)")   // OldTripodRenderer
		}
		string(current.parsed < "26.1") {
			replace("GuiGraphicsExtractor", "GuiGraphics")
			replace("g.text(", "g.drawString(")   // realcamera's own screens
			replace("g.textWithWordWrap(", "g.drawWordWrap(")
			replace("PayloadTypeRegistry.serverboundPlay()", "PayloadTypeRegistry.playC2S()")   // Fabric API
			replace("PayloadTypeRegistry.clientboundPlay()", "PayloadTypeRegistry.playS2C()")
			replace("api.creativetab.v1.CreativeModeTabEvents", "api.itemgroup.v1.ItemGroupEvents")
			replace("CreativeModeTabEvents.modifyOutputEvent(", "ItemGroupEvents.modifyEntriesEvent(")
			replace("rendering.v1.ClientTooltipComponentCallback", "rendering.v1.TooltipComponentCallback")
			replace("renderer.state.level.LevelRenderState", "renderer.state.LevelRenderState")
			replace("public void extractImage(Font", "public void renderImage(Font")
			replace(".getClientLevel()", ".getClientWorld()")   // the test code
			replace(".withDeltaTicks(", ".withTickDelta(")
			replace(".entityTags()", ".getTags()")
			replace(".getDefaultClockTime()", ".getDayTime()")
			replace("renderer.state.level.CameraRenderState", "renderer.state.CameraRenderState")
			replace("renderer/state/level/CameraRenderState", "renderer/state/CameraRenderState")
			replace("client.keymapping.v1.KeyMappingHelper", "client.keybinding.v1.KeyBindingHelper")
			replace("KeyMappingHelper.registerKeyMapping", "KeyBindingHelper.registerKeyBinding")
		}
	}
}
