package com.itsthejimjam.realcamera.test.harness.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

//? if >=1.19.4 {
import net.minecraft.client.gui.components.Renderable;
//?} else
/*import net.minecraft.client.gui.components.Widget;*/
import net.minecraft.client.gui.screens.Screen;

@Mixin(Screen.class)
public interface ScreenAccess {
	@Accessor("renderables")
	//? if >=1.19.4 {
	List<Renderable> pm$renderables();
	//?} else
	/*List<Widget> pm$renderables();*/
}
