package gkappa.modernsplash.reload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import gkappa.modernsplash.ModernSplash;

public class ReloadOverlay {

    private static final long FRAME_NANOS = 1000000000L / 30;
    private static Thread clientThread;
    private static ReloadOverlay active;
    private static ReloadOverlay fading;

    private volatile ReloadProgress progress;
    private final ReloadRenderer renderer = new ReloadRenderer();
    private final ReloadFocus focus;
    private WorldClient mouseWorld;
    private GuiScreen pauseMenu;
    private ReloadDisplay display;
    private long lastFrame;
    private long lastPump;
    private long started;
    private long finishedAt;
    private float displayed;
    private boolean drawing;
    private boolean renderFailed;

    private ReloadOverlay(ReloadFocus focus) {
        this.focus = focus;
    }

    public static void enable() {
        clientThread = Thread.currentThread();
    }

    public static void duringReload(Runnable reload) {
        if (Thread.currentThread() != clientThread || active != null) {
            reload.run();
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        boolean playing = client.theWorld != null && client.currentScreen == null
            && client.inGameHasFocus
            && client.gameSettings.pauseOnLostFocus
            && (!client.gameSettings.touchscreen || !Mouse.isButtonDown(1));
        ReloadOverlay overlay = new ReloadOverlay(new ReloadFocus(playing));
        if (playing) overlay.mouseWorld = client.theWorld;
        if (fading != null) {
            overlay.pauseMenu = fading.pauseMenu;
            fading.renderer.close();
            fading = null;
        }
        overlay.focus.sample(Display.isActive());
        active = overlay;
        try {
            overlay.draw();
            if (!overlay.renderFailed) {
                try {
                    overlay.display = overlay.renderer.openDisplay(overlay::fraction, overlay.started, overlay.focus);
                } catch (RuntimeException | LinkageError e) {
                    ModernSplash.LOGGER.warn("Using the client thread for the reload display", e);
                }
            }
            reload.run();
            if (!overlay.renderFailed) {
                overlay.finishedAt = Math.max(System.nanoTime(), overlay.started + 1000000000L);
                fading = overlay;
            }
        } finally {
            active = null;
            if (overlay.display != null) {
                overlay.display.close();
                overlay.displayed = Math.max(overlay.displayed, overlay.display.displayed());
            }
            overlay.lastFrame = System.nanoTime();
            if (fading == null) overlay.renderer.close();
            overlay.updateInput(client);
        }
    }

    public static boolean hidesPauseMenu(GuiScreen screen) {
        if (fading == null || !(screen instanceof GuiIngameMenu)) return false;
        fading.updateInput(Minecraft.getMinecraft());
        return fading.pauseMenu == screen;
    }

    private void updateInput(Minecraft client) {
        if (mouseWorld == null) return;
        focus.sample(Display.isActive());
        if (client.theWorld == mouseWorld) {
            if (client.currentScreen == null) {
                if (!focus.lost() || !client.gameSettings.pauseOnLostFocus) return;
                // GUI initialization can call back into resource loading.
                mouseWorld = null;
                client.displayInGameMenu();
            }
            if (client.currentScreen instanceof GuiIngameMenu) pauseMenu = client.currentScreen;
        }
        mouseWorld = null;
    }

    public static void afterReloadListener() {
        if (Thread.currentThread() == clientThread && active != null && active.focus.lost()) {
            active.updateInput(Minecraft.getMinecraft());
        }
    }

    public static void track(ReloadProgress progress) {
        if (Thread.currentThread() == clientThread && active != null) active.progress = progress;
    }

    private float fraction() {
        ReloadProgress tracked = progress;
        return tracked == null ? 0 : tracked.fraction();
    }

    public static void checkpoint() {
        if (Thread.currentThread() != clientThread || active == null) return;
        if (!active.presenting()) active.draw();
        else active.releaseMouseIfLost();
    }

    public static void pumpWindow() {
        if (Thread.currentThread() != clientThread || active == null || active.presenting()) return;
        long now = System.nanoTime();
        if (!active.drawing && now - active.lastPump >= FRAME_NANOS) {
            active.lastPump = now;
            if (now - active.started < 500000000L) active.draw();
            Display.processMessages();
            active.focus.sample(Display.isActive());
            active.releaseMouseIfLost();
        }
    }

    public static void drawTransition() {
        if (fading == null) return;
        Minecraft client = Minecraft.getMinecraft();
        fading.updateInput(client);
        long now = System.nanoTime();
        float elapsed = Math.max(0f, (now - fading.finishedAt) / 1000000000f);
        float opacity = Math.min(Math.min(1, (now - fading.started) / 500000000f), 2 - elapsed);
        if (opacity > 0) {
            fading.smooth(1, now);
            fading.renderer.draw(
                fading.displayed,
                opacity,
                elapsed < 1 ? Math.max(0.15f, opacity) : opacity,
                Math.max(0, 1 - elapsed),
                false);
        } else {
            ReloadOverlay finished = fading;
            fading = null;
            finished.renderer.close();
        }
    }

    private void releaseMouseIfLost() {
        if (focus.lost() && mouseWorld != null) {
            Minecraft client = Minecraft.getMinecraft();
            if (client.theWorld == mouseWorld && client.currentScreen == null) client.setIngameNotInFocus();
        }
    }

    private boolean presenting() {
        return display != null && display.isAvailable();
    }

    private void smooth(float target, long now) {
        double retention = Math.pow(0.95, (now - lastFrame) * 6e-8);
        displayed = (float) (target - (target - displayed) * retention);
        lastFrame = now;
    }

    private void draw() {
        long now = System.nanoTime();
        if (drawing || renderFailed || (lastFrame != 0 && now - lastFrame < FRAME_NANOS)) return;
        drawing = true;
        try {
            float target = Math.max(displayed, fraction());
            // Match vanilla's 5% interpolation at 60 FPS even when checkpoints are irregular.
            smooth(target, now);
            if (started == 0) started = now;
            float opacity = Math.min(1, (now - started) / 500000000f);
            renderer.draw(displayed, opacity, Math.max(0.15f, opacity), 1, opacity < 1);
            Display.swapBuffers();
            lastPump = now;
            Display.processMessages();
            focus.sample(Display.isActive());
            releaseMouseIfLost();
        } catch (RuntimeException | LWJGLException e) {
            renderFailed = true;
            ModernSplash.LOGGER.warn("Could not draw the resource reload overlay", e);
        } finally {
            drawing = false;
        }
    }
}
