package me.cxiy.cxvisuals.legacy.gpu;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

/** A linked shader pair, compiled from the same sources the newest version ships. */
public final class GlProgram {
  public static final int PROJECTION = 0;
  public static final int TRANSFORMS = 1;
  public static final int GLOBALS = 2;
  public static final int CUSTOM = 3;

  private static final Pattern INCLUDE =
      Pattern.compile("^#(?:include|moj_import) <([a-z0-9_]+):([a-z0-9_./]+)>$", Pattern.MULTILINE);
  private static final int SAMPLERS = 4;
  private static final int LOG_LIMIT = 4096;

  private final int id;

  private GlProgram(int id) {
    this.id = id;
  }

  public int id() {
    return id;
  }

  /** Compiles and links {@code shaders/core/<path>}, binding the shared uniform blocks. */
  public static GlProgram load(Identifier vertex, Identifier fragment) {
    int program = GL20.glCreateProgram();
    GL20.glAttachShader(program, compile(vertex, ".vsh", GL20.GL_VERTEX_SHADER));
    GL20.glAttachShader(program, compile(fragment, ".fsh", GL20.GL_FRAGMENT_SHADER));
    GL20.glLinkProgram(program);
    if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
      throw new IllegalStateException(
          "Cannot link " + fragment + ": " + GL20.glGetProgramInfoLog(program, LOG_LIMIT));
    }
    GlProgram linked = new GlProgram(program);
    linked.block("Projection", PROJECTION);
    linked.block("DynamicTransforms", TRANSFORMS);
    linked.block("Globals", GLOBALS);
    int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    GL20.glUseProgram(program);
    for (int i = 0; i < SAMPLERS; i++) {
      linked.sampler("Sampler" + i, i);
    }
    GL20.glUseProgram(previous);
    return linked;
  }

  /** Points the named uniform block at a binding index, if the program declares it. */
  public void block(String name, int binding) {
    int index = GL31.glGetUniformBlockIndex(id, name);
    if (index != GL31.GL_INVALID_INDEX) {
      GL31.glUniformBlockBinding(id, index, binding);
    }
  }

  /** Points the named sampler at a texture unit; the program must be in use. */
  public void sampler(String name, int unit) {
    int location = GL20.glGetUniformLocation(id, name);
    if (location >= 0) {
      GL20.glUniform1i(location, unit);
    }
  }

  private static int compile(Identifier shader, String extension, int type) {
    String path =
        "/assets/" + shader.namespace() + "/shaders/" + shader.path() + extension;
    int id = GL20.glCreateShader(type);
    GL20.glShaderSource(
        id,
        read(path)
            .replace("gl_VertexIndex", "gl_VertexID")
            .replace("gl_InstanceIndex", "gl_InstanceID"));
    GL20.glCompileShader(id);
    if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
      throw new IllegalStateException(
          "Cannot compile " + path + ": " + GL20.glGetShaderInfoLog(id, LOG_LIMIT));
    }
    return id;
  }

  private static String read(String path) {
    String source;
    try (InputStream stream = GlProgram.class.getResourceAsStream(path)) {
      if (stream == null) {
        throw new IllegalStateException("Missing shader " + path);
      }
      source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("Cannot read shader " + path, e);
    }
    Matcher include = INCLUDE.matcher(source);
    StringBuilder out = new StringBuilder();
    while (include.find()) {
      String namespace = include.group(1);
      String folder =
          namespace.equals("minecraft") ? "cxvisuals/shaders/legacy/include" : namespace + "/shaders/include";
      include.appendReplacement(
          out, Matcher.quoteReplacement(read("/assets/" + folder + "/" + include.group(2))));
    }
    include.appendTail(out);
    return out.toString();
  }
}
