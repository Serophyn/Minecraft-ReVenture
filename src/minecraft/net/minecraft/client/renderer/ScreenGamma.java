package net.minecraft.client.renderer;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * The Legacy Console style "Gamma" slider. Once the whole frame (world, HUD and menus) has been drawn, it is copied into a
 * texture and drawn back through a tiny shader that applies a gamma curve. 50% leaves the picture untouched.
 */
public class ScreenGamma
{
    private static final String VERTEX =
        "#version 110\n"
        + "void main() { gl_Position = gl_Vertex; gl_TexCoord[0] = gl_MultiTexCoord0; }\n";
    private static final String FRAGMENT =
        "#version 110\n"
        + "uniform sampler2D screen;\n"
        + "uniform float exponent;\n"
        + "void main() { vec3 c = texture2D(screen, gl_TexCoord[0].st).rgb; gl_FragColor = vec4(pow(c, vec3(exponent)), 1.0); }\n";

    private static int program;
    private static int screenUniform;
    private static int exponentUniform;
    private static boolean failed;
    private static int texture = -1;
    private static int textureWidth;
    private static int textureHeight;
    private static final FloatBuffer EXPONENT = BufferUtils.createFloatBuffer(1);

    /** Call with the finished frame still bound. setting is the slider position, 0 to 1. */
    public static void apply(float setting, int width, int height)
    {
        if (failed || !OpenGlHelper.areShadersSupported() || Math.abs(setting - 0.5F) < 0.005F || width <= 0 || height <= 0)
        {
            return;
        }

        if (program == 0 && !createProgram())
        {
            failed = true;
            return;
        }

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);

        if (texture == -1)
        {
            texture = GlStateManager.generateTexture();
            textureWidth = 0;
        }

        GlStateManager.bindTexture(texture);

        if (width != textureWidth || height != textureHeight)
        {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, width, height, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer)null);
            textureWidth = width;
            textureHeight = height;
        }

        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);

        GlStateManager.viewport(0, 0, width, height);
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();

        // 0% -> darker (exponent 1.74), 100% -> brighter (exponent 0.57)
        EXPONENT.clear();
        EXPONENT.put((float)Math.pow(2.0D, (0.5D - (double)setting) * 1.6D));
        EXPONENT.flip();
        OpenGlHelper.glUseProgram(program);
        OpenGlHelper.glUniform1i(screenUniform, 0);
        OpenGlHelper.glUniform1(exponentUniform, EXPONENT);

        Tessellator tessellator = Tessellator.getInstance();
        VertexBuffer buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(-1.0D, -1.0D, 0.0D).tex(0.0D, 0.0D).endVertex();
        buffer.pos(1.0D, -1.0D, 0.0D).tex(1.0D, 0.0D).endVertex();
        buffer.pos(1.0D, 1.0D, 0.0D).tex(1.0D, 1.0D).endVertex();
        buffer.pos(-1.0D, 1.0D, 0.0D).tex(0.0D, 1.0D).endVertex();
        tessellator.draw();

        OpenGlHelper.glUseProgram(0);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }

    private static boolean createProgram()
    {
        int vertex = compile(OpenGlHelper.GL_VERTEX_SHADER, VERTEX);
        int fragment = compile(OpenGlHelper.GL_FRAGMENT_SHADER, FRAGMENT);

        if (vertex == 0 || fragment == 0)
        {
            return false;
        }

        int id = OpenGlHelper.glCreateProgram();
        OpenGlHelper.glAttachShader(id, vertex);
        OpenGlHelper.glAttachShader(id, fragment);
        OpenGlHelper.glLinkProgram(id);

        if (OpenGlHelper.glGetProgrami(id, OpenGlHelper.GL_LINK_STATUS) == 0)
        {
            LogManager.getLogger().warn("[Gamma] Couldn't link shader: " + OpenGlHelper.glGetProgramInfoLog(id, 1024));
            return false;
        }

        program = id;
        screenUniform = OpenGlHelper.glGetUniformLocation(id, "screen");
        exponentUniform = OpenGlHelper.glGetUniformLocation(id, "exponent");
        return true;
    }

    private static int compile(int type, String source)
    {
        byte[] bytes = source.getBytes();
        ByteBuffer code = BufferUtils.createByteBuffer(bytes.length);
        code.put(bytes);
        code.flip();
        int shader = OpenGlHelper.glCreateShader(type);
        OpenGlHelper.glShaderSource(shader, code);
        OpenGlHelper.glCompileShader(shader);

        if (OpenGlHelper.glGetShaderi(shader, OpenGlHelper.GL_COMPILE_STATUS) == 0)
        {
            LogManager.getLogger().warn("[Gamma] Couldn't compile shader: " + OpenGlHelper.glGetShaderInfoLog(shader, 1024));
            return 0;
        }

        return shader;
    }
}
