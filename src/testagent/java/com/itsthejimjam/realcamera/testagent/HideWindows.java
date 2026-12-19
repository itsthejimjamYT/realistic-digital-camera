package com.itsthejimjam.realcamera.testagent;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Release-jar smoke tests (tools/prodtest.sh, agent argument "hide"): the game runs with only the released mod, so no
 * test mixin hides its window. Here GLFW itself is changed as LWJGL loads it, whatever the loader or the game's names:
 * every window is made hidden, unfocused and far off-screen, and the calls that would show, focus, flash, iconify,
 * restore or maximize a window do nothing. Never used by the normal test runs (their test mixins do this).
 */
final class HideWindows {
	static final String GLFW = "org/lwjgl/glfw/GLFW";
	private static final int GLFW_FOCUSED = 0x20001, GLFW_VISIBLE = 0x20004, GLFW_FOCUS_ON_SHOW = 0x2000C;
	private static final java.util.Set<String> NO_OPS = java.util.Set.of("glfwShowWindow", "glfwFocusWindow",
			"glfwRequestWindowAttention", "glfwIconifyWindow", "glfwRestoreWindow", "glfwMaximizeWindow");

	private HideWindows() {
	}

	static final String TINYFD = "org/lwjgl/util/tinyfd/TinyFileDialogs";

	/** LWJGL's native message boxes and file dialogs (tinyfd_*): each answers at once as if cancelled, nothing opens. */
	static byte[] rewriteTinyfd(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
				MethodVisitor mv = super.visitMethod(access, name, desc, sig, exc);
				// tinyfd_getGlobalChar / getGlobalInt / setGlobalInt are settings, not dialogs: 26.x's start-up reads
				// tinyfd_version through getGlobalChar and stops on null
				if (!(name.startsWith("tinyfd_") || name.startsWith("ntinyfd_")) || name.contains("Global")
						|| (access & Opcodes.ACC_NATIVE) != 0) {
					return mv;
				}
				return answerAtOnce(mv, desc);
			}
		}, 0);
		System.out.println("[pmtest-agent] tinyfd dialogs kept shut");
		return writer.toByteArray();
	}

	/**
	 * The method's whole body becomes "return nothing / 0 / null" (the old body is dropped: code left after a return
	 * would need stack map frames, and the class would fail verification). Returns null: the original body is skipped.
	 */
	/**
	 * Sodium's and Embeddium's own Windows message box (`.../client/platform/MessageBox.showMessageBox`, used by their
	 * start-up checks, e.g. "Unsupported LWJGL"): it answers at once; the check's text is in the log already (they log it
	 * first) and the mod then ends the game itself.
	 */
	static boolean isModMessageBox(String name) {
		return name.endsWith("/sodium/client/platform/MessageBox");
	}

	static byte[] rewriteModMessageBox(byte[] bytes, String cls) {
		ClassReader reader = new ClassReader(bytes);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
				MethodVisitor mv = super.visitMethod(access, name, desc, sig, exc);
				return name.equals("showMessageBox") && (access & Opcodes.ACC_ABSTRACT) == 0 ? answerAtOnce(mv, desc) : mv;
			}
		}, 0);
		System.out.println("[pmtest-agent] message box of " + cls + " kept shut");
		return writer.toByteArray();
	}

	private static MethodVisitor answerAtOnce(MethodVisitor mv, String desc) {
		mv.visitCode();
		switch (org.objectweb.asm.Type.getReturnType(desc).getSort()) {
			case org.objectweb.asm.Type.VOID -> mv.visitInsn(Opcodes.RETURN);
			case org.objectweb.asm.Type.LONG -> { mv.visitInsn(Opcodes.LCONST_0); mv.visitInsn(Opcodes.LRETURN); }
			case org.objectweb.asm.Type.FLOAT -> { mv.visitInsn(Opcodes.FCONST_0); mv.visitInsn(Opcodes.FRETURN); }
			case org.objectweb.asm.Type.DOUBLE -> { mv.visitInsn(Opcodes.DCONST_0); mv.visitInsn(Opcodes.DRETURN); }
			case org.objectweb.asm.Type.OBJECT, org.objectweb.asm.Type.ARRAY -> { mv.visitInsn(Opcodes.ACONST_NULL); mv.visitInsn(Opcodes.ARETURN); }
			default -> { mv.visitInsn(Opcodes.ICONST_0); mv.visitInsn(Opcodes.IRETURN); }
		}
		mv.visitMaxs(0, 0);
		mv.visitEnd();
		return null;
	}

	static byte[] rewrite(byte[] bytes) {
		ClassReader reader = new ClassReader(bytes);
		ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
				MethodVisitor mv = super.visitMethod(access, name, desc, sig, exc);
				if (NO_OPS.contains(name) && desc.equals("(J)V")) {
					return answerAtOnce(mv, desc);
				}
				if (name.equals("glfwCreateWindow") && desc.endsWith(")J")) {
					return new MethodVisitor(Opcodes.ASM9, mv) {
						@Override
						public void visitCode() {
							super.visitCode();
							hint(GLFW_VISIBLE);
							hint(GLFW_FOCUSED);
							hint(GLFW_FOCUS_ON_SHOW);
						}

						private void hint(int which) {
							super.visitLdcInsn(which);
							super.visitInsn(Opcodes.ICONST_0);
							super.visitMethodInsn(Opcodes.INVOKESTATIC, GLFW, "glfwWindowHint", "(II)V", false);
						}

						@Override
						public void visitInsn(int opcode) {
							if (opcode == Opcodes.LRETURN) {   // the new window's handle: moved far off-screen
								super.visitInsn(Opcodes.DUP2);
								super.visitLdcInsn(-20000);
								super.visitLdcInsn(-20000);
								super.visitMethodInsn(Opcodes.INVOKESTATIC, GLFW, "glfwSetWindowPos", "(JII)V", false);
							}
							super.visitInsn(opcode);
						}
					};
				}
				return mv;
			}
		}, 0);
		System.out.println("[pmtest-agent] GLFW windows kept hidden");
		return writer.toByteArray();
	}
}
