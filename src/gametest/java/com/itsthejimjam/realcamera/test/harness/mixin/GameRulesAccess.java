package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=26.1
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game rules' own map (from 26.1 saved apart from the level data); empty before that. */
//? if >=26.1 {
@Mixin(net.minecraft.world.level.gamerules.GameRules.class)
public interface GameRulesAccess {
	@Accessor("rules")
	net.minecraft.world.level.gamerules.GameRuleMap pm$rules();
}
//?} else if >=1.21.11 {
/*@Mixin(net.minecraft.world.level.gamerules.GameRules.class)
public interface GameRulesAccess {
}
*///?} else {
/*@Mixin(net.minecraft.world.level.GameRules.class)
public interface GameRulesAccess {
}
*///?}
