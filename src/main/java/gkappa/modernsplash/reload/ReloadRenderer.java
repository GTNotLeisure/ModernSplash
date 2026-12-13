package gkappa.modernsplash.reload;

import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.DoubleSupplier;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import gkappa.modernsplash.CustomSplash;
import gkappa.modernsplash.SplashProperties;
import gkappa.modernsplash.SplashTheme;
import gkappa.modernsplash.reload.sdl.SdlReloadDisplay;

public class ReloadRenderer implements AutoCloseable {

    private int logo;
    private float aspect;
    private SplashTheme theme;

    public ReloadRenderer() {}

    public ReloadRenderer(SplashTheme theme) {
        this.theme = theme;
    }

    public ReloadDisplay openDisplay(DoubleSupplier progress, long start) {
        return openDisplay(progress, start, new ReloadFocus(false));
    }

    public ReloadDisplay openDisplay(DoubleSupplier progress, long start, ReloadFocus focus) {
        if (ReloadRenderer.class.getResource("/org/lwjglx/Lwjgl3ifyEventLoop.class") == null) return null;
        Minecraft client = Minecraft.getMinecraft();
        int scale = new ScaledResolution(client, Display.getWidth(), Display.getHeight()).getScaleFactor();
        return SdlReloadDisplay
            .open(theme, logo, aspect, client.getFramebuffer().framebufferTexture, scale, progress, start, focus);
    }

    public void draw(float progress, float logoAlpha, float backgroundAlpha, float barAlpha,
        boolean showPreviousFrame) {
        draw(progress, logoAlpha, backgroundAlpha, barAlpha, showPreviousFrame, true);
    }

    public void drawPreview(float progress, float logoAlpha, float backgroundAlpha, float barAlpha) {
        draw(progress, logoAlpha, backgroundAlpha, barAlpha, false, false);
    }

    private void draw(float progress, float logoAlpha, float backgroundAlpha, float barAlpha, boolean showPreviousFrame,
        boolean directToDisplay) {
        int width = Display.getWidth();
        int height = Display.getHeight();
        if (width <= 0 || height <= 0) return;
        if (theme == null) theme = SplashTheme.from(SplashProperties.read());
        boolean separateTargets = GLContext.getCapabilities().OpenGL30
            || GLContext.getCapabilities().GL_ARB_framebuffer_object;
        int target = separateTargets ? GL30.GL_DRAW_FRAMEBUFFER : GL30.GL_FRAMEBUFFER;
        int framebuffer = OpenGlHelper.framebufferSupported ? GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) : 0;
        int program = OpenGlHelper.shadersSupported ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) : 0;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0, width, height, 0, -1, 1);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glMatrixMode(GL11.GL_TEXTURE);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        try {
            if (directToDisplay) OpenGlHelper.func_153171_g(target, 0);
            if (program != 0) OpenGlHelper.func_153161_d(0);
            GL11.glViewport(0, 0, width, height);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glColorMask(true, true, true, true);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            if (showPreviousFrame && OpenGlHelper.isFramebufferEnabled()) {
                Framebuffer scene = Minecraft.getMinecraft()
                    .getFramebuffer();
                scene.bindFramebufferTexture();
                color(0xFFFFFF, 1);
                texturedQuad(
                    0,
                    height,
                    width,
                    0,
                    (float) scene.framebufferWidth / scene.framebufferTextureWidth,
                    (float) scene.framebufferHeight / scene.framebufferTextureHeight);
            }
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            color(theme.background(), backgroundAlpha);
            GL11.glBegin(GL11.GL_QUADS);
            rectangle(0, 0, width, height);
            GL11.glEnd();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            if (logo == 0) loadLogo();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, logo);
            color(theme.logo(), logoAlpha);
            float span = Math.min(width * 0.75f, height);
            float logoWidth = Math.min(span, span * aspect / 4);
            float left = (width - logoWidth) / 2;
            float top = (height - logoWidth / aspect) / 2;
            texturedQuad(left, top, width - left, height - top, 1, 1);

            if (barAlpha <= 0) return;
            int pixel = new ScaledResolution(Minecraft.getMinecraft(), width, height).getScaleFactor();
            float y = Math.round(height * 0.8325f);
            left = (width - span) / 2;
            float right = left + span;
            top = y - 5 * pixel;
            float bottom = y + 5 * pixel;
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glBegin(GL11.GL_QUADS);
            color(theme.barBorder(), barAlpha);
            rectangle(left, top, right, bottom);
            color(theme.barBackground(), barAlpha);
            rectangle(left + pixel, top + pixel, right - pixel, bottom - pixel);
            color(theme.bar(), barAlpha);
            rectangle(
                left + 2 * pixel,
                top + 2 * pixel,
                left + 2 * pixel + (span - 4 * pixel) * progress,
                bottom - 2 * pixel);
            GL11.glEnd();
        } finally {
            GL11.glMatrixMode(GL11.GL_TEXTURE);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            // Restore the framebuffer before its saved draw buffer selection.
            if (directToDisplay) OpenGlHelper.func_153171_g(target, framebuffer);
            GL11.glPopAttrib();
            if (program != 0) OpenGlHelper.func_153161_d(program);
        }
    }

    private void loadLogo() {
        File path = new File(Minecraft.getMinecraft().mcDataDir, theme.resourcePackPath());
        IResourcePack pack = CustomSplash.createResourcePack(path);
        try (Closeable archive = pack instanceof Closeable ? (Closeable) pack : null;
            InputStream source = CustomSplash.open(theme.logoTexture(), pack)) {
            BufferedImage image = ImageIO.read(source);
            if (image == null) throw new IOException("Unsupported logo format");
            BufferedImage wordmark = visibleArtwork(image);
            aspect = (float) wordmark.getWidth() / wordmark.getHeight();
            logo = GL11.glGenTextures();
            TextureUtil.uploadTextureImageAllocate(logo, wordmark, true, true);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read splash logo " + theme.logoTexture(), e);
        }
    }

    private static BufferedImage visibleArtwork(BufferedImage image) {
        if (!image.getColorModel()
            .hasAlpha()) return image;
        int width = image.getWidth();
        int height = image.getHeight();
        int left = width, right = -1, top = height, bottom = -1;
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int x = 0; x < width; x++) {
                if ((row[x] >>> 24) == 0) continue;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = y;
            }
        }
        return right < left ? image : image.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    private static void color(int rgb, float alpha) {
        GL11.glColor4ub((byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb, (byte) Math.round(alpha * 255));
    }

    private static void texturedQuad(float left, float top, float right, float bottom, float u, float v) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 0);
        GL11.glVertex2f(left, top);
        GL11.glTexCoord2f(u, 0);
        GL11.glVertex2f(right, top);
        GL11.glTexCoord2f(u, v);
        GL11.glVertex2f(right, bottom);
        GL11.glTexCoord2f(0, v);
        GL11.glVertex2f(left, bottom);
        GL11.glEnd();
    }

    private static void rectangle(float left, float top, float right, float bottom) {
        GL11.glVertex2f(left, top);
        GL11.glVertex2f(right, top);
        GL11.glVertex2f(right, bottom);
        GL11.glVertex2f(left, bottom);
    }

    @Override
    public void close() {
        if (logo != 0) TextureUtil.deleteTexture(logo);
        logo = 0;
    }
}
