package com.itsthejimjam.realcamera.testagent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Java agent for background test runs on NeoForge / Forge (never in the shipped jar): the loaders show an error
 * WINDOW of their own when the game fails to start (a Swing or native message box, outside the game's window, which the
 * test mixins keep hidden). Here those methods print the error to the log and end the process instead. AWT is also
 * fixed to headless before anything asks, so no other Swing window can open either.
 * The classes and methods are the loaders' own (read in their jars, see docs/porting-notes.md).
 */
public final class NoDialogs {
	/** class -> method names whose body becomes "print, then end the process". */
	private static final Map<String, Set<String>> TARGETS = Map.of(
			// NeoForge 26.2 (FML 11.0): the fatal startup error (Swing dialog or tinyfd message box)
			"net/neoforged/fml/startup/FatalErrorReporting", Set.of("reportFatalError"),
			"net/neoforged/fml/loading/ImmediateWindowHandler", Set.of("displayFatalErrorAndExit"));

	private NoDialogs() {
	}

	/** checking the agent: the rewritten class to a folder (system property pmagent.dump) */
	static byte[] dump(String name, byte[] out) {
		String dump = System.getProperty("pmagent.dump");
		if (dump != null) {
			try {
				java.nio.file.Files.write(java.nio.file.Path.of(dump, name.replace('/', '.') + ".class"), out);
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}
		return out;
	}

	public static void premain(String args, Instrumentation inst) {
		boolean hide = args != null && java.util.Arrays.asList(args.split(",")).contains("hide");
		System.setProperty("java.awt.headless", "true");
		java.awt.GraphicsEnvironment.isHeadless();   // the answer is kept from now on, whatever is set later
		inst.addTransformer(new ClassFileTransformer() {
			@Override
			public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
				if (hide && (HideWindows.GLFW.equals(name) || HideWindows.TINYFD.equals(name))) {
					// release-jar smoke tests: no test mixin hides the window there. If the rewrite fails the class
					// would load as it is and could show a window: the game is ended at once instead.
					try {
						return dump(name, HideWindows.GLFW.equals(name) ? HideWindows.rewrite(bytes) : HideWindows.rewriteTinyfd(bytes));
					} catch (Throwable e) {
						System.out.println("[pmtest-agent] FAIL: could not rewrite " + name + ": " + e);
						Runtime.getRuntime().halt(98);
					}
				}
				if (name != null && HideWindows.isModMessageBox(name)) {
					try {
						return dump(name, HideWindows.rewriteModMessageBox(bytes, name));
					} catch (Throwable e) {
						System.out.println("[pmtest-agent] FAIL: could not rewrite " + name + ": " + e);
						Runtime.getRuntime().halt(98);
					}
				}
				Set<String> methods = name == null ? null : TARGETS.get(name);
				if (methods == null) {
					return null;
				}
				byte[] out = dump(name, rewrite(bytes, methods));
				System.out.println("[pmtest-agent] error window of " + name + " switched off");
				return out;
			}
		});
		System.out.println("[pmtest-agent] loader error windows switched off");
	}

	private static byte[] rewrite(byte[] bytes, Set<String> methods) {
		ClassReader reader = new ClassReader(bytes);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String mname, String desc, String sig, String[] exc) {
				MethodVisitor mv = super.visitMethod(access, mname, desc, sig, exc);
				if (!methods.contains(mname)) {
					return mv;
				}
				return new MethodVisitor(Opcodes.ASM9, mv) {
					@Override
					public void visitCode() {
						super.visitCode();
						// print what the window would have shown (the first argument, a Throwable or a String)
						Type[] params = Type.getArgumentTypes(desc);
						int slot = (access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
						super.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "err", "Ljava/io/PrintStream;");
						super.visitLdcInsn("[pmtest-agent] the loader's error window was kept shut: " + mname);
						super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/String;)V", false);
						if (params.length > 0 && params[0].getSort() == Type.OBJECT) {
							super.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "err", "Ljava/io/PrintStream;");
							super.visitVarInsn(Opcodes.ALOAD, slot);
							super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/Object;)V", false);
							if (params[0].getInternalName().equals("java/lang/Throwable")) {
								super.visitVarInsn(Opcodes.ALOAD, slot);
								super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Throwable", "printStackTrace", "()V", false);
							}
						}
						super.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Runtime", "getRuntime", "()Ljava/lang/Runtime;", false);
						super.visitInsn(Opcodes.ICONST_1);
						super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Runtime", "halt", "(I)V", false);
						// never reached; the original body follows (kept, so the method stays valid)
					}
				};
			}
		}, 0);
		return writer.toByteArray();
	}
}
