package gkappa.modernsplash;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.nio.IntBuffer;
import java.util.Iterator;
import java.util.Properties;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.FileResourcePack;
import net.minecraft.client.resources.FolderResourcePack;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.crash.CrashReport;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.util.ResourceLocation;

import org.apache.commons.io.IOUtils;
import org.apache.logging.log4j.Level;
import org.lwjgl.BufferUtils;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.Drawable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.SharedDrawable;
import org.lwjgl.util.glu.GLU;

import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.common.EnhancedRuntimeException;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.ProgressManager;
import cpw.mods.fml.common.ProgressManager.ProgressBar;
import cpw.mods.fml.common.asm.FMLSanityChecker;
import gkappa.modernsplash.StartupRenderer.Stage;

/**
 * @deprecated not a stable API, will break, don't use this yet
 */

public class CustomSplash {

    public static Drawable d;
    public static volatile boolean pause = false;
    public static volatile boolean done = false;
    // Disabled debug state: keeping this commented avoids altering the normal splash shutdown path.
    // public static volatile boolean finishRequested = false;
    public static Thread thread;
    public static volatile Throwable threadError;
    public static int angle = 0;
    public static int Frame = 120;
    public static final Lock lock = new ReentrantLock(true);
    private static StartupRenderer renderer;

    public static final IResourcePack mcPack = Minecraft.getMinecraft().mcDefaultResourcePack;
    public static final IResourcePack fmlPack = createResourcePack(FMLSanityChecker.fmlLocation);
    public static IResourcePack miscPack;

    public static Properties config;

    public static boolean enabled;
    public static boolean displayStartupTimeOnMainMenu = true;
    public static boolean enableTimer = true;
    public static final Semaphore mutex = new Semaphore(1);

    public static void saveAndApply(Properties changes) throws IOException {
        Properties properties = SplashProperties.read();
        properties.putAll(changes);
        SplashConfig settings = SplashConfig.from(properties);
        if (assetsChanged(properties)) {
            glPushAttrib(GL_ALL_ATTRIB_BITS);
            try (StartupRenderer ignored = new StartupRenderer(settings)) {
                // Validate new artwork before committing it to the startup configuration.
            } finally {
                glPopAttrib();
            }
        }
        SplashProperties.save(properties);
        apply(properties, settings);
    }

    private static boolean assetsChanged(Properties properties) {
        if (config == null) return true;
        for (String key : new String[] { "logoTexture", "fontTexture", "forgeTexture", "resourcePackPath", "forgeLogo",
            "enabled" }) {
            if (!properties.getProperty(key)
                .equals(config.getProperty(key))) return true;
        }
        return false;
    }

    private static void apply(Properties properties, SplashConfig settings) {
        config = properties;
        enableTimer = settings.enableTimer();
        displayStartupTimeOnMainMenu = settings.timeOnMainMenu();
        enabled = settings.enabled() && (!FMLClientHandler.instance()
            .hasOptifine() || Launch.blackboard.containsKey("optifine.ForgeSplashCompatible"));
        SplashTheme theme = settings.theme();
        miscPack = createResourcePack(new File(Minecraft.getMinecraft().mcDataDir, theme.resourcePackPath()));
    }

    public static void start() {
        done = false;
        Properties properties = SplashProperties.read();
        SplashConfig settings = SplashConfig.from(properties);
        apply(properties, settings);
        try {
            SplashProperties.save(properties);
        } catch (IOException e) {
            FMLLog.log(Level.ERROR, e, "Could not save the splash.properties file");
        }

        if (!enabled) return;
        // getting debug info out of the way, while we still can
        FMLCommonHandler.instance()
            .registerCrashCallable(new ICrashCallable() {

                public String call() {
                    return "' Vendor: '" + glGetString(GL_VENDOR)
                        + "' Version: '"
                        + glGetString(GL_VERSION)
                        + "' Renderer: '"
                        + glGetString(GL_RENDERER)
                        + "'";
                }

                public String getLabel() {
                    return "GL info";
                }
            });
        CrashReport report = CrashReport.makeCrashReport(new Throwable() {

            @Override
            public String getMessage() {
                return "This is just a prompt for computer specs to be printed. THIS IS NOT A ERROR";
            }

            @Override
            public void printStackTrace(final PrintWriter s) {
                s.println(getMessage());
            }

            @Override
            public void printStackTrace(final PrintStream s) {
                s.println(getMessage());
            }
        }, "Loading screen debug info");
        System.out.println(report.getCompleteReport());

        try {
            d = new SharedDrawable(Display.getDrawable());
            Display.getDrawable()
                .releaseContext();
            d.makeCurrent();
        } catch (LWJGLException e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
        thread = new Thread(new Runnable() {

            @Override
            public void run() {
                setGL();
                renderer = new StartupRenderer(settings);
                while (!done) {
                    ProgressBar first = null, penult = null, last = null;
                    Iterator<ProgressBar> i = ProgressManager.barIterator();
                    while (i.hasNext()) {
                        if (first == null) first = i.next();
                        else {
                            penult = last;
                            last = i.next();
                        }
                    }

                    long elapsed = ModernSplash.doneTime > 0 ? ModernSplash.doneTime
                        : ManagementFactory.getRuntimeMXBean()
                            .getUptime();
                    renderer.draw(
                        Display.getWidth(),
                        Display.getHeight(),
                        elapsed,
                        angle++,
                        Stage.from(first),
                        Stage.from(penult),
                        Stage.from(last));

                    mutex.acquireUninterruptibly();
                    try {
                        Display.update();
                    } finally {
                        mutex.release();
                    }

                    if (pause) {
                        clearGL();
                        setGL();
                    }
                    // Disabled debug exit gate: leave the original finish timing untouched.
                    // if (finishRequested && StartupDebugDelay.canFinishSplash()) {
                    // done = true;
                    // continue;
                    // }
                    Display.sync(Frame);
                }
                clearGL();
            }

            public void setGL() {
                lock.lock();
                try {
                    Display.getDrawable()
                        .makeCurrent();
                } catch (LWJGLException e) {
                    e.printStackTrace();
                    throw new RuntimeException(e);
                }
                glDisable(GL_LIGHTING);
                glDisable(GL_DEPTH_TEST);
                glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            }

            public void clearGL() {
                Minecraft mc = Minecraft.getMinecraft();
                mc.displayWidth = Display.getWidth();
                mc.displayHeight = Display.getHeight();
                mc.resize(mc.displayWidth, mc.displayHeight);
                glClearColor(1, 1, 1, 1);
                glEnable(GL_DEPTH_TEST);
                glDepthFunc(GL_LEQUAL);
                glEnable(GL_ALPHA_TEST);
                glAlphaFunc(GL_GREATER, .1f);
                try {
                    Display.getDrawable()
                        .releaseContext();
                } catch (LWJGLException e) {
                    e.printStackTrace();
                    throw new RuntimeException(e);
                } finally {
                    lock.unlock();
                }
            }
        });
        thread.setUncaughtExceptionHandler((t, e) -> {
            FMLLog.log(Level.ERROR, e, "Splash thread Exception");
            threadError = e;
        });
        thread.start();
        checkThreadState();
    }

    public static void checkThreadState() {
        if (thread.getState() == Thread.State.TERMINATED || threadError != null) {
            throw new IllegalStateException("Splash thread", threadError);
        }
    }

    /**
     * Call before you need to explicitly modify GL context state during loading.
     * Resource loading doesn't usually require this call.
     * Call {@link #resume()} when you're done.
     *
     * @deprecated not a stable API, will break, don't use this yet
     */
    @Deprecated
    public static void pause() {
        if (!enabled) return;
        checkThreadState();
        pause = true;
        lock.lock();
        try {
            d.releaseContext();
            Display.getDrawable()
                .makeCurrent();
        } catch (LWJGLException e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
    }

    /**
     * @deprecated not a stable API, will break, don't use this yet
     */
    @Deprecated
    public static void resume() {
        if (!enabled) return;
        checkThreadState();
        pause = false;
        try {
            Display.getDrawable()
                .releaseContext();
            d.makeCurrent();
        } catch (LWJGLException e) {
            e.printStackTrace();
            throw new RuntimeException(e);
        }
        lock.unlock();
    }

    public static void finish() {
        if (!enabled) return;
        try {
            checkThreadState();
            // Disabled debug finish hook: do not intercept the regular splash shutdown flow.
            // finishRequested = true;
            // if (StartupDebugDelay.canFinishSplash()) {
            done = true;
            // }
            thread.join();
            d.releaseContext();
            Display.getDrawable()
                .makeCurrent();
            renderer.close();
            renderer = null;
        } catch (Exception e) {
            e.printStackTrace();
            if (disableSplash()) {
                throw new EnhancedRuntimeException(e) {

                    @Override
                    protected void printStackTrace(WrappedPrintStream stream) {
                        stream.println("SplashProgress has detected a error loading Minecraft.");
                        stream.println("This can sometimes be caused by bad video drivers.");
                        stream.println(
                            "We have automatically disabeled the new Splash Screen in config/splash.properties.");
                        stream.println("Try reloading minecraft before reporting any errors.");
                    }
                };
            } else {
                throw new EnhancedRuntimeException(e) {

                    @Override
                    protected void printStackTrace(WrappedPrintStream stream) {
                        stream.println("SplashProgress has detected a error loading Minecraft.");
                        stream.println("This can sometimes be caused by bad video drivers.");
                        stream.println("Please try disabeling the new Splash Screen in config/splash.properties.");
                        stream.println("After doing so, try reloading minecraft before reporting any errors.");
                    }
                };
            }
        }
    }

    public static boolean disableSplash() {
        enabled = false;
        config.setProperty("enabled", "false");
        try {
            SplashProperties.save(config);
        } catch (IOException e) {
            FMLLog.log(Level.ERROR, e, "Could not save the splash.properties file");
            return false;
        }
        return true;
    }

    public static IResourcePack createResourcePack(File file) {
        if (file.isDirectory()) {
            return new FolderResourcePack(file);
        } else {
            return new FileResourcePack(file);
        }
    }

    public static final IntBuffer buf = BufferUtils.createIntBuffer(4 * 1024 * 1024);

    public static class Texture {

        public final ResourceLocation location;
        public final int name;
        public final int width;
        public final int height;
        public final int frames;
        public final int size;

        public Texture(ResourceLocation location) {
            this(location, miscPack);
        }

        public Texture(ResourceLocation location, IResourcePack pack) {
            this.location = location;
            int allocated = 0;
            try (InputStream source = open(location, pack);
                ImageInputStream stream = ImageIO.createImageInputStream(source)) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) throw new IOException("No suitable reader found for image" + location);
                ImageReader reader = readers.next();
                BufferedImage[] images;
                try {
                    reader.setInput(stream);
                    frames = reader.getNumImages(true);
                    images = new BufferedImage[frames];
                    for (int i = 0; i < frames; i++) {
                        images[i] = reader.read(i);
                    }
                } finally {
                    reader.dispose();
                }
                int size = 1;
                width = images[0].getWidth();
                height = images[0].getHeight();
                if ((long) width * height > buf.capacity()) throw new IOException("Image is too large: " + location);
                int limit = glGetInteger(GL_MAX_TEXTURE_SIZE);
                while ((size / width) * (size / height) < frames) {
                    size *= 2;
                    if (size > limit) throw new IOException("Texture atlas is too large: " + location);
                }
                this.size = size;
                glEnable(GL_TEXTURE_2D);
                synchronized (CustomSplash.class) {
                    name = glGenTextures();
                    allocated = name;
                    glBindTexture(GL_TEXTURE_2D, name);
                }
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexImage2D(
                    GL_TEXTURE_2D,
                    0,
                    GL_RGBA,
                    size,
                    size,
                    0,
                    GL_BGRA,
                    GL_UNSIGNED_INT_8_8_8_8_REV,
                    (IntBuffer) null);
                checkGLError("Texture creation");
                for (int i = 0; i * (size / width) < frames; i++) {
                    for (int j = 0; i * (size / width) + j < frames && j < size / width; j++) {
                        buf.clear();
                        BufferedImage image = images[i * (size / width) + j];
                        for (int k = 0; k < height; k++) {
                            for (int l = 0; l < width; l++) {
                                buf.put(image.getRGB(l, k));
                            }
                        }
                        buf.position(0)
                            .limit(width * height);
                        glTexSubImage2D(
                            GL_TEXTURE_2D,
                            0,
                            j * width,
                            i * height,
                            width,
                            height,
                            GL_BGRA,
                            GL_UNSIGNED_INT_8_8_8_8_REV,
                            buf);
                        checkGLError("Texture uploading");
                    }
                }
                glBindTexture(GL_TEXTURE_2D, 0);
                glDisable(GL_TEXTURE_2D);
            } catch (IOException | RuntimeException e) {
                if (allocated != 0) glDeleteTextures(allocated);
                throw new IllegalArgumentException("Could not load " + location, e);
            }
        }

        public ResourceLocation getLocation() {
            return location;
        }

        public int getName() {
            return name;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public int getFrames() {
            return frames;
        }

        public int getSize() {
            return size;
        }

        public void bind() {
            glBindTexture(GL_TEXTURE_2D, name);
        }

        public void delete() {
            glDeleteTextures(name);
        }

        public float getU(int frame, float u) {
            int currentFrame = frame % frames;
            int columns = size / width;
            return width * (currentFrame % columns + u) / size;
        }

        public float getV(int frame, float v) {
            int currentFrame = frame % frames;
            int columns = size / width;
            int row = currentFrame / columns;
            return height * (row + v) / size;
        }

        public void texCoord(int frame, float u, float v) {
            glTexCoord2f(getU(frame, u), getV(frame, v));
        }
    }

    public static class SplashFontRenderer extends FontRenderer {

        private final Texture texture;
        private final IResourcePack pack;

        public SplashFontRenderer(Texture texture, IResourcePack pack) {
            super(Minecraft.getMinecraft().gameSettings, texture.getLocation(), null, false);
            this.texture = texture;
            this.pack = pack;
            super.onResourceManagerReload(null);
        }

        @Override
        protected void bindTexture(ResourceLocation location) {
            // FontRenderer calls this before the subclass fields are initialized.
            if (texture != null) texture.bind();
        }

        @Override
        protected InputStream getResourceInputStream(ResourceLocation location) throws IOException {
            // FontRenderer does not close its streams.
            try (InputStream source = pack == null ? mcPack.getInputStream(location) : open(location, pack)) {
                return new ByteArrayInputStream(IOUtils.toByteArray(source));
            }
        }
    }

    public static void drawVanillaScreen() throws LWJGLException {
        if (!enabled) {
            Minecraft.getMinecraft()
                .loadScreen();
        }
    }

    public static void clearVanillaResources(TextureManager renderEngine, ResourceLocation mojangLogo) {
        if (!enabled) {
            renderEngine.deleteTexture(mojangLogo);
        }
    }

    public static void checkGLError(String where) {
        int err = GL11.glGetError();
        if (err != 0) {
            throw new IllegalStateException(where + ": " + GLU.gluErrorString(err));
        }
    }

    public static InputStream open(ResourceLocation loc) throws IOException {
        return open(loc, miscPack);
    }

    public static InputStream open(ResourceLocation loc, IResourcePack override) throws IOException {
        if (override.resourceExists(loc)) {
            return override.getInputStream(loc);
        } else if (fmlPack.resourceExists(loc)) {
            return fmlPack.getInputStream(loc);
        }
        return mcPack.getInputStream(loc);
    }

    public static int bytesToMb(long bytes) {
        return (int) (bytes / 1024L / 1024L);
    }

}
