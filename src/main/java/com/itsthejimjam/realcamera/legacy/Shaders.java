package com.itsthejimjam.realcamera.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.itsthejimjam.realcamera.client.PhotoControls;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Minecraft before 1.21.2: compiles the mod's post shaders (assets/<ns>/shaders/<path>.fsh, with #moj_import). */
final class Shaders {
	private Shaders() {
	}

	/** Draws one triangle over the whole picture; texCoord 0..1 (as the newer game's core/screenquad). */
	private static final String VERTEX = """
			#version 330

			out vec2 texCoord;

			void main() {
			    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
			    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
			    texCoord = uv;
			}
			""";

	private static final Pattern IMPORT = Pattern.compile("^\\s*#moj_import\\s*<([^>]+)>\\s*$");

	static int program(ResourceLocation fragment) {
		String src;
		try {
			src = read(ResourceLocation.fromNamespaceAndPath(fragment.getNamespace(), "shaders/" + fragment.getPath() + ".fsh"));
		} catch (IOException e) {
			throw new IllegalStateException("shader " + fragment + " not found", e);
		}
		int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX, "screen quad");
		int fs = compile(GL20.GL_FRAGMENT_SHADER, src, fragment.toString());
		int p = GL20.glCreateProgram();
		GL20.glAttachShader(p, vs);
		GL20.glAttachShader(p, fs);
		GL20.glLinkProgram(p);
		GL20.glDeleteShader(vs);
		GL20.glDeleteShader(fs);
		if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
			String log = GL20.glGetProgramInfoLog(p);
			GL20.glDeleteProgram(p);
			throw new IllegalStateException("shader " + fragment + " did not link: " + log);
		}
		PhotoControls.LOGGER.info("[realcamera] post shader {} compiled", fragment);
		return p;
	}

	private static int compile(int kind, String src, String name) {
		int s = GL20.glCreateShader(kind);
		GL20.glShaderSource(s, src);
		GL20.glCompileShader(s);
		if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
			String log = GL20.glGetShaderInfoLog(s);
			GL20.glDeleteShader(s);
			throw new IllegalStateException("shader " + name + " did not compile: " + log);
		}
		return s;
	}

	/** A shader file with its #moj_import lines replaced by the files they name (shaders/include/...). */
	private static String read(ResourceLocation file) throws IOException {
		StringBuilder out = new StringBuilder();
		try (BufferedReader r = com.itsthejimjam.realcamera.client.Mc.reader(file)) {
			String line;
			while ((line = r.readLine()) != null) {
				Matcher m = IMPORT.matcher(line);
				if (m.matches()) {
					ResourceLocation inc = ResourceLocation.parse(m.group(1));
					out.append(read(ResourceLocation.fromNamespaceAndPath(inc.getNamespace(), "shaders/include/" + inc.getPath())));
				} else {
					out.append(line).append('\n');
				}
			}
		}
		return out.toString();
	}
}
