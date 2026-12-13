package gkappa.modernsplash.gui;

import static org.lwjgl.opengl.GL11.*;

import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;

import gkappa.modernsplash.CustomSplash;
import gkappa.modernsplash.SplashConfig;
import gkappa.modernsplash.StartupRenderer;
import gkappa.modernsplash.StartupRenderer.Stage;
import gkappa.modernsplash.reload.ReloadRenderer;

public class SplashPreviewScreen extends GuiScreen {

    private static final String[] PHASES = { "Constructing", "Pre-initializing", "Initializing", "Loading textures",
        "Post-initializing", "Finishing" };
    private static final String[] MODS = { "Minecraft", "Forge", "ModernSplash" };

    private final SplashConfigScreen parent;
    private final SplashConfig settings;
    private final long started = System.nanoTime();
    private final ReloadRenderer reload;
    private StartupRenderer startup;

    public SplashPreviewScreen(SplashConfigScreen parent, SplashConfig settings, boolean previewStartup) {
        this.parent = parent;
        this.settings = settings;
        reload = previewStartup ? null : new ReloadRenderer(settings.theme());
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long elapsed = (System.nanoTime() - started) / 1_000_000L;
        try {
            if (reload == null) drawStartup(elapsed);
            else drawReload(elapsed);
        } catch (RuntimeException e) {
            parent.assetError(e);
            mc.displayGuiScreen(parent);
        }
    }

    private void drawStartup(long elapsed) {
        int time = (int) (elapsed % 10_000);
        int phase = Math.min(time / 1500, PHASES.length - 1);
        int step = Math.min(1500, time - phase * 1500);
        Stage main = new Stage("Loading", PHASES[phase], Math.min(time / 1500, PHASES.length), PHASES.length);
        Stage mods = new Stage("Mods", MODS[Math.min(step / 500, MODS.length - 1)], step / 50, 30);
        Stage textures = phase == 3 ? new Stage("Stitching", "Atlas", step / 5, 300) : null;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glMatrixMode(GL_PROJECTION);
        glPushMatrix();
        glMatrixMode(GL_MODELVIEW);
        glPushMatrix();
        try {
            glDisable(GL_LIGHTING);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_ALPHA_TEST);
            glDisable(GL_CULL_FACE);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            if (startup == null) startup = new StartupRenderer(settings);
            int angle = (int) (elapsed * CustomSplash.Frame / 1000);
            startup.draw(mc.displayWidth, mc.displayHeight, time, angle, main, mods, textures);
        } finally {
            glMatrixMode(GL_MODELVIEW);
            glPopMatrix();
            glMatrixMode(GL_PROJECTION);
            glPopMatrix();
            glPopAttrib();
        }
    }

    private void drawReload(long elapsed) {
        float seconds = (elapsed % 7_000) / 1000f;
        float progress = Math.min(1, seconds / 5);
        float finished = Math.max(0, seconds - 5);
        float opacity = Math.min(Math.min(1, seconds * 2), 2 - finished);
        if (opacity < 1) drawDefaultBackground();
        reload.drawPreview(
            progress,
            opacity,
            finished < 1 ? Math.max(0.15f, opacity) : opacity,
            Math.max(0, 1 - finished));
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
    }

    @Override
    public void onGuiClosed() {
        if (startup != null) startup.close();
        if (reload != null) reload.close();
    }
}
