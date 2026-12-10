package gkappa.modernsplash.reload.sdl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.LockSupport;
import java.util.function.DoubleSupplier;

import org.apache.commons.io.IOUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_EventFilter;
import org.lwjgl.sdl.SDL_WindowEvent;
import org.lwjglx.Lwjgl3ifyEventLoop;
import org.lwjglx.opengl.Display;
import org.lwjglx.opengl.SharedDrawable;

import gkappa.modernsplash.ModernSplash;
import gkappa.modernsplash.SplashTheme;
import gkappa.modernsplash.reload.ReloadDisplay;
import gkappa.modernsplash.reload.ReloadFocus;
import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;
import me.eigenraven.lwjgl3ify.client.MainThreadExec;

@Lwjgl3Aware
public class SdlReloadDisplay implements ReloadDisplay {

    // This separate context must use driver state directly. Angelica tracks the game's context.
    @Lwjgl3Aware
    private abstract static class NativeGL extends GL33C {
    }

    private final CountDownLatch ready = new CountDownLatch(1);
    private final Thread thread;
    private volatile boolean running = true;
    private volatile float displayed;
    private volatile boolean available;

    private SdlReloadDisplay(SharedDrawable surface, SplashTheme theme, int logo, float aspect, int scene, int scale,
        DoubleSupplier progress, long start, ReloadFocus focus) {
        thread = new Thread(
            () -> render(surface, theme, logo, aspect, scene, scale, progress, start, focus),
            "ModernSplash reload display");
        thread.setDaemon(true);
        thread.start();
        boolean interrupted = false;
        while (ready.getCount() != 0) {
            try {
                ready.await();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread()
            .interrupt();
    }

    public static SdlReloadDisplay open(SplashTheme theme, int logo, float aspect, int scene, int scale,
        DoubleSupplier progress, long start) {
        return open(theme, logo, aspect, scene, scale, progress, start, new ReloadFocus(false));
    }

    public static SdlReloadDisplay open(SplashTheme theme, int logo, float aspect, int scene, int scale,
        DoubleSupplier progress, long start, ReloadFocus focus) {
        NativeGL.glFinish();
        SharedDrawable surface = new SharedDrawable(Display.getDrawable());
        return new SdlReloadDisplay(surface, theme, logo, aspect, scene, scale, progress, start, focus);
    }

    private void render(SharedDrawable surface, SplashTheme theme, int logo, float aspect, int scene, int scale,
        DoubleSupplier progress, long start, ReloadFocus focus) {
        long window = Display.getWindow();
        int program = 0;
        boolean current = false;
        SDL_EventFilter watch = null;
        boolean watching = false;
        try {
            int windowId = SDLVideo.SDL_GetWindowID(window);
            watch = SDL_EventFilter.create((userdata, event) -> {
                if (SDL_WindowEvent.ntype(event) == SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST
                    && SDL_WindowEvent.nwindowID(event) == windowId) focus.sample(false);
                return true;
            });
            watching = SDLEvents.SDL_AddEventWatch(watch, 0);
            if (!SDLVideo.SDL_GL_MakeCurrent(window, surface.getContext().sdlContext)) {
                throw new IllegalStateException(SDLError.SDL_GetError());
            }
            current = true;
            GL.createCapabilities();
            program = createProgram();
            NativeGL.glUseProgram(program);
            NativeGL.glBindVertexArray(NativeGL.glGenVertexArrays());
            NativeGL.glBindTexture(NativeGL.GL_TEXTURE_2D, scene);
            NativeGL.glActiveTexture(NativeGL.GL_TEXTURE1);
            NativeGL.glBindTexture(NativeGL.GL_TEXTURE_2D, logo);
            NativeGL.glUniform1i(uniform(program, "logo"), 1);
            NativeGL.glUniform1f(uniform(program, "aspect"), aspect);
            NativeGL.glUniform1f(uniform(program, "pixel"), scale);
            setColor(program, "background", theme.background());
            setColor(program, "tint", theme.logo());
            setColor(program, "border", theme.barBorder());
            setColor(program, "track", theme.barBackground());
            setColor(program, "fill", theme.bar());
            int size = uniform(program, "size");
            int fade = uniform(program, "fade");
            int fraction = uniform(program, "progress");
            long previous = System.nanoTime();
            available = true;
            boolean released = false;
            while (running) {
                long now = System.nanoTime();
                float target = Math.max(displayed, (float) progress.getAsDouble());
                displayed = target - (target - displayed) * (float) Math.pow(0.95, (now - previous) * 6e-8);
                previous = now;
                int width = Display.getWidth();
                int height = Display.getHeight();
                NativeGL.glViewport(0, 0, width, height);
                NativeGL.glUniform2f(size, width, height);
                NativeGL.glUniform1f(fade, Math.min(1, (now - start) / 500000000f));
                NativeGL.glUniform1f(fraction, displayed);
                NativeGL.glDrawArrays(NativeGL.GL_TRIANGLES, 0, 3);
                if (!SDLVideo.SDL_GL_SwapWindow(window)) throw new IllegalStateException(SDLError.SDL_GetError());
                ready.countDown();
                Lwjgl3ifyEventLoop.pumpEvents();
                focus.sample(Display.isActive());
                if (!released && focus.lost()) {
                    MainThreadExec.runOnMainThread(() -> { SDLMouse.SDL_SetWindowRelativeMouseMode(window, false); });
                    released = true;
                }
                LockSupport.parkNanos(Math.max(0, 16666667L - (System.nanoTime() - now)));
            }
        } catch (RuntimeException | LinkageError | IOException e) {
            ModernSplash.LOGGER.warn("Independent reload display unavailable, using client checkpoints", e);
        } finally {
            available = false;
            ready.countDown();
            if (watching) SDLEvents.SDL_RemoveEventWatch(watch, 0);
            if (watch != null) watch.free();
            if (program != 0) {
                NativeGL.glUseProgram(0);
                NativeGL.glDeleteProgram(program);
            }
            if (current) {
                SDLVideo.SDL_GL_MakeCurrent(window, 0);
                GL.setCapabilities(null);
            }
            surface.destroy();
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public float displayed() {
        return displayed;
    }

    @Override
    public void close() {
        running = false;
        LockSupport.unpark(thread);
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread()
            .interrupt();
    }

    private static int createProgram() throws IOException {
        String vertex = "#version 330 core\nvoid main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);"
            + "gl_Position=vec4(p*2.0-1.0,0,1);}";
        String fragment;
        try (InputStream input = SdlReloadDisplay.class
            .getResourceAsStream("/assets/modernsplash/shaders/reload.frag")) {
            if (input == null) throw new IOException("Missing reload fragment shader");
            fragment = IOUtils.toString(input, StandardCharsets.UTF_8);
        }
        int program = NativeGL.glCreateProgram();
        try {
            attach(program, NativeGL.GL_VERTEX_SHADER, vertex);
            attach(program, NativeGL.GL_FRAGMENT_SHADER, fragment);
            NativeGL.glLinkProgram(program);
            if (NativeGL.glGetProgrami(program, NativeGL.GL_LINK_STATUS) == 0) {
                throw new IllegalStateException(NativeGL.glGetProgramInfoLog(program));
            }
            return program;
        } catch (RuntimeException | Error failure) {
            NativeGL.glDeleteProgram(program);
            throw failure;
        }
    }

    private static void attach(int program, int type, String source) {
        int shader = NativeGL.glCreateShader(type);
        try {
            NativeGL.glShaderSource(shader, source);
            NativeGL.glCompileShader(shader);
            if (NativeGL.glGetShaderi(shader, NativeGL.GL_COMPILE_STATUS) == 0) {
                throw new IllegalStateException(NativeGL.glGetShaderInfoLog(shader));
            }
            NativeGL.glAttachShader(program, shader);
        } finally {
            NativeGL.glDeleteShader(shader);
        }
    }

    private static int uniform(int program, String name) {
        return NativeGL.glGetUniformLocation(program, name);
    }

    private static void setColor(int program, String name, int rgb) {
        NativeGL
            .glUniform3f(uniform(program, name), (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }
}
