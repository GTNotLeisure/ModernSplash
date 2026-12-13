package gkappa.modernsplash;

import static org.lwjgl.opengl.GL11.*;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraftforge.common.ForgeVersion;

import org.apache.commons.lang3.StringUtils;
import org.embeddedt.archaicfix.config.ArchaicConfig;

import com.github.bsideup.jabel.Desugar;
import com.sun.management.OperatingSystemMXBean;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ProgressManager.ProgressBar;
import gkappa.modernsplash.CustomSplash.SplashFontRenderer;
import gkappa.modernsplash.CustomSplash.Texture;

public class StartupRenderer implements AutoCloseable {

    @Desugar
    public record Stage(String title, String message, int step, int steps) {

        public static Stage from(ProgressBar bar) {
            return bar == null ? null : new Stage(bar.getTitle(), bar.getMessage(), bar.getStep(), bar.getSteps());
        }
    }

    private static final int BAR_WIDTH = 400;
    private static final int BAR_HEIGHT = 20;
    private final SplashConfig settings;
    private final SplashTheme theme;
    private final int fontColor;
    private final String version = Loader.MC_VERSION + "-" + ForgeVersion.getVersion();
    private final int versionPadding;
    private Texture fontTexture;
    private Texture logoTexture;
    private Texture forgeTexture;
    private final SplashFontRenderer fontRenderer;
    private long cpuSampleTime;
    private String cpuText;
    private float memoryColorPercent;
    private long memoryColorChangeTime;

    public StartupRenderer(SplashConfig settings) {
        this.settings = settings;
        fontColor = settings.font();
        theme = settings.theme();
        File path = new File(Minecraft.getMinecraft().mcDataDir, theme.resourcePackPath());
        IResourcePack pack = CustomSplash.createResourcePack(path);
        try (Closeable archive = pack instanceof Closeable ? (Closeable) pack : null) {
            logoTexture = new Texture(theme.logoTexture(), pack);
            if (settings.forgeLogo()) forgeTexture = new Texture(settings.forgeTexture(), pack);
            fontTexture = new Texture(settings.fontTexture(), pack);
            fontRenderer = new SplashFontRenderer(fontTexture, pack);
            versionPadding = fontRenderer.getStringWidth(version) * 2 + 4;
        } catch (IOException | RuntimeException e) {
            close();
            throw new IllegalStateException("Could not load the startup artwork", e);
        }
    }

    public void draw(int w, int h, long elapsed, int angle, Stage first, Stage penult, Stage last) {
        if (w <= 0 || h <= 0) return;
        int background = theme.background();
        glClearColor((background >> 16 & 255) / 255f, (background >> 8 & 255) / 255f, (background & 255) / 255f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        float scale = Math.min(w / 640f, h / 480f);
        float centerX = w / 2f;
        float centerY = h / 2f;

        glViewport(0, 0, w, h);
        glMatrixMode(GL_PROJECTION);
        glLoadIdentity();
        glOrtho(0, w, h, 0, -1, 1);
        glMatrixMode(GL_MODELVIEW);
        glLoadIdentity();

        float logoSize = 256 * scale;
        setColor(theme.logo());
        drawTexture(logoTexture, 0, centerX, centerY, logoSize, logoSize);

        if (settings.showMemory()) {
            glPushMatrix();
            glTranslatef(centerX - (BAR_WIDTH * scale) / 2, 20 * scale, 0);
            glScalef(scale, scale, 1);
            drawMemoryBar();
            glPopMatrix();
        }

        if (settings.enableTimer()) {
            glPushMatrix();
            setColor(fontColor);
            glTranslatef(4 * scale, h - 20 * scale, 0);
            glScalef(2 * scale, 2 * scale, 1);
            glEnable(GL_TEXTURE_2D);
            fontRenderer.drawString(timer(elapsed), 0, 0, fontColor);
            glDisable(GL_TEXTURE_2D);
            glPopMatrix();
        }

        if (first != null) {
            glPushMatrix();
            glTranslatef(centerX - (BAR_WIDTH * scale) / 2, h - 180 * scale, 0);
            glScalef(scale, scale, 1);
            drawBar(first);
            if (penult != null) {
                glTranslatef(0, 45, 0);
                drawBar(penult);
            }
            if (last != null) {
                glTranslatef(0, 45, 0);
                drawBar(last);
            }
            glPopMatrix();
        }

        if (settings.forgeLogo()) drawForge(w, h, scale, angle);

        glPushMatrix();
        setColor(fontColor);
        float textPadding = versionPadding * scale;
        glTranslatef(w - textPadding, h - 20 * scale, 0);
        glScalef(2 * scale, 2 * scale, 1);
        glEnable(GL_TEXTURE_2D);
        fontRenderer.drawString(version, 0, 0, fontColor);
        glDisable(GL_TEXTURE_2D);
        glPopMatrix();
    }

    private void drawForge(int width, int height, float scale, int angle) {
        float halfWidth = forgeTexture.getWidth() * scale / 2;
        float halfHeight = forgeTexture.getHeight() * scale / 2;
        float margin = settings.logoOffset() * scale;
        // Reserve the full rotation envelope between the progress bars and the window edge.
        float radius = (float) Math.hypot(halfWidth, halfHeight);
        float extentX = settings.rotate() ? radius : halfWidth;
        float extentY = settings.rotate() ? radius : halfHeight;
        float space = (width - BAR_WIDTH * scale) / 2 - margin - 4 * scale;
        float fit = Math.min(1, space / (2 * extentX));
        if (fit <= 0) return;
        int frame = angle % CustomSplash.Frame * forgeTexture.getFrames() / CustomSplash.Frame;
        glPushMatrix();
        glTranslatef(width - extentX * fit - margin, height - extentY * fit - margin - 20 * scale, 0);
        if (settings.rotate()) glRotatef(angle, 0, 0, 1);
        setColor(0xFFFFFF);
        drawTexture(forgeTexture, frame, 0, 0, halfWidth * fit, halfHeight * fit);
        glPopMatrix();
    }

    private void drawTexture(Texture texture, int frame, float x, float y, float halfWidth, float halfHeight) {
        glEnable(GL_TEXTURE_2D);
        texture.bind();
        glBegin(GL_QUADS);
        texture.texCoord(frame, 0, 0);
        glVertex2f(x - halfWidth, y - halfHeight);
        texture.texCoord(frame, 0, 1);
        glVertex2f(x - halfWidth, y + halfHeight);
        texture.texCoord(frame, 1, 1);
        glVertex2f(x + halfWidth, y + halfHeight);
        texture.texCoord(frame, 1, 0);
        glVertex2f(x + halfWidth, y - halfHeight);
        glEnd();
        glDisable(GL_TEXTURE_2D);
    }

    private String timer(long startupTime) {
        String elapsed = "Startup: " + duration(startupTime);
        return MSLoadingPlugin.expectedTime > 0 ? elapsed + " / ~" + duration(MSLoadingPlugin.expectedTime) : elapsed;
    }

    private String duration(long milliseconds) {
        return milliseconds / 60000 + "m " + milliseconds / 1000 % 60 + "s";
    }

    private void setColor(int color) {
        glColor3ub((byte) (color >> 16), (byte) (color >> 8), (byte) color);
    }

    private void drawBox(int w, int h) {
        glBegin(GL_QUADS);
        glVertex2f(0, 0);
        glVertex2f(0, h);
        glVertex2f(w, h);
        glVertex2f(w, 0);
        glEnd();
    }

    private void drawBar(Stage stage) {
        String progress = stage.step() + "/" + stage.steps();
        glPushMatrix();
        glScalef(2, 2, 1);
        glEnable(GL_TEXTURE_2D);
        fontRenderer.drawString(stage.title() + " " + progress + " - " + stage.message(), 0, 0, fontColor);
        glDisable(GL_TEXTURE_2D);
        glPopMatrix();
        // Forge reports the current step before executing it.
        drawTrack((stage.step() + 1f) / (stage.steps() + 1f), theme.bar(), -1, null);
    }

    private void drawTrack(float progress, int fill, float allocated, String label) {
        glPushMatrix();
        glTranslatef(0, 20, 0);
        setColor(theme.barBorder());
        drawBox(BAR_WIDTH, BAR_HEIGHT);
        setColor(theme.barBackground());
        glTranslatef(2, 2, 0);
        drawBox(BAR_WIDTH - 4, BAR_HEIGHT - 4);
        glTranslatef(2, 2, 0);
        setColor(fill);
        drawBox((int) ((BAR_WIDTH - 8) * progress), BAR_HEIGHT - 8);
        if (allocated >= 0) {
            glPushMatrix();
            setColor(theme.bar());
            glTranslatef((BAR_WIDTH - 8) * allocated - 2, 0, 0);
            drawBox(2, BAR_HEIGHT - 8);
            glPopMatrix();
        }
        if (label != null) {
            glTranslatef((BAR_WIDTH - 8) / 2f - fontRenderer.getStringWidth(label), -1, 0);
            glScalef(2, 2, 1);
            glEnable(GL_TEXTURE_2D);
            fontRenderer.drawString(label, 0, 0, fontColor);
            glDisable(GL_TEXTURE_2D);
        }
        glPopMatrix();
    }

    private void drawMemoryBar() {
        long now = System.nanoTime();
        if (cpuText == null || now - cpuSampleTime >= 500_000_000L) {
            OperatingSystemMXBean os = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
            double load = os == null ? -1 : os.getSystemCpuLoad();
            cpuText = load >= 0 ? "CPU : " + getCpuString((int) (load * 100)) : "CPU: N/A";
            cpuSampleTime = now;
        }
        Runtime runtime = Runtime.getRuntime();
        int maxMemory = CustomSplash.bytesToMb(runtime.maxMemory());
        int totalMemory = CustomSplash.bytesToMb(runtime.totalMemory());
        int usedMemory = totalMemory - CustomSplash.bytesToMb(runtime.freeMemory());
        float used = usedMemory / (float) maxMemory;
        String progress = getMemoryString(usedMemory) + " / " + getMemoryString(maxMemory);
        boolean archaic = settings.showArchFixMemory() && Loader.isModLoaded("archaicfix")
            && ArchaicConfig.showSplashMemoryBar;
        String title = (archaic ? "Memory Used / Total" : "Memory Usage : " + progress) + "  " + cpuText;

        glPushMatrix();
        glScalef(2, 2, 1);
        glEnable(GL_TEXTURE_2D);
        int x = archaic ? 0 : (BAR_WIDTH - fontRenderer.getStringWidth(title) * 2) / 4;
        fontRenderer.drawString(title, x, 0, fontColor);
        glDisable(GL_TEXTURE_2D);
        glPopMatrix();

        if (used > memoryColorPercent || now - memoryColorChangeTime > 1_000_000_000L) {
            memoryColorChangeTime = now;
            memoryColorPercent = used;
        }
        int fill = memoryColorPercent < 0.75f ? settings.memoryGood()
            : memoryColorPercent < 0.85f ? settings.memoryWarn() : settings.memoryLow();
        float allocated = archaic || settings.showTotalMemoryLine() ? totalMemory / (float) maxMemory : -1;
        drawTrack(used, fill, allocated, archaic ? progress : null);
    }

    private String getMemoryString(int memory) {
        return StringUtils.leftPad(Integer.toString(memory), 4, ' ') + " MB";
    }

    private String getCpuString(int cpu) {
        return StringUtils.leftPad(Integer.toString(cpu), 3, ' ') + " %";
    }

    @Override
    public void close() {
        if (fontTexture != null) fontTexture.delete();
        if (logoTexture != null) logoTexture.delete();
        if (forgeTexture != null) forgeTexture.delete();
        fontTexture = null;
        logoTexture = null;
        forgeTexture = null;
    }
}
