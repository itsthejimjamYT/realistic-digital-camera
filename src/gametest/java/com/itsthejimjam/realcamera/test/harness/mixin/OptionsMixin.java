package com.itsthejimjam.realcamera.test.harness.mixin;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import com.itsthejimjam.realcamera.test.harness.impl.Mcx;
import com.itsthejimjam.realcamera.test.harness.impl.OptionsHooks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=1.19
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

/**
 * The test options (as Fabric's API sets them), and every option's value at that point kept, so each test starts from
 * them. The game's own option walk (processOptions with its package-private FieldAccess) is used through a proxy:
 * the interface can't be named here, and its methods are told apart by their argument types, not their names.
 */
@Mixin(Options.class)
public class OptionsMixin implements OptionsHooks {
	@Unique
	private static final Map<String, Object> PM_DEFAULTS = new HashMap<>();

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pm$testOptions(CallbackInfo ci) {
		Mcx.initOptions((Options) (Object) this);
		pm$walk(false);
	}

	//? if <1.19.3 {
	/*@org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
	private it.unimi.dsi.fastutil.objects.Object2FloatMap<net.minecraft.sounds.SoundSource> sourceVolumes;

	@Override
	public void pm$setVolume(net.minecraft.sounds.SoundSource source, float volume) {
		sourceVolumes.put(source, volume);
	}
	*///?}

	@Override
	public void pm$restoreDefaults() {
		pm$walk(true);
	}

	@Unique
	@SuppressWarnings("unchecked")
	private void pm$walk(boolean restore) {
		Method walk = null;
		for (Method m : Options.class.getDeclaredMethods()) {
			// FieldAccess has another name in a real install: it is the interface inside Options with the most methods
			if (m.getParameterCount() == 1 && m.getReturnType() == void.class && m.getParameterTypes()[0].isInterface()
					&& m.getParameterTypes()[0].getName().startsWith(Options.class.getName() + "$")
					&& (walk == null || m.getParameterTypes()[0].getMethods().length > walk.getParameterTypes()[0].getMethods().length)) {
				walk = m;
			}
		}
		if (walk == null) {
			throw new IllegalStateException("Options has no processOptions(FieldAccess)");
		}
		Class<?> access = walk.getParameterTypes()[0];
		Object visitor = Proxy.newProxyInstance(access.getClassLoader(), new Class<?>[] {access}, (proxy, m, a) -> {
			if (m.getDeclaringClass() == Object.class) {
				return switch (m.getName()) {
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == a[0];
					default -> "test options walk";
				};
			}
			String key = (String) a[0];
			if (restore && !PM_DEFAULTS.containsKey(key)) {   // added after the game made its options (Forge's mod keys)
				//? if >=1.19 {
				return a.length == 2 && a[1] instanceof OptionInstance<?> ? null : a[1];
				//?} else
				/*return a[1];*/
			}
			//? if >=1.19 {
			if (a.length == 2 && a[1] instanceof OptionInstance<?> option) {
				if (restore) {
					((OptionInstance<Object>) option).set(PM_DEFAULTS.get(key));
				} else {
					PM_DEFAULTS.put(key, option.get());
				}
				return null;
			}
			//?}
			if (restore) {
				return PM_DEFAULTS.get(key);
			}
			PM_DEFAULTS.put(key, a[1]);
			return a[1];
		});
		try {
			// this code runs inside Options, so its lookup may call the private method
			MethodHandles.lookup().unreflect(walk).invokeWithArguments(this, visitor);
		} catch (Throwable e) {
			throw new RuntimeException("walking the options", e);
		}
	}
}
