package gkappa.modernsplash;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalTime;
import java.util.Properties;

import net.minecraft.util.ResourceLocation;

import com.github.bsideup.jabel.Desugar;

import cpw.mods.fml.common.FMLLog;

@Desugar
public record SplashTheme(ResourceLocation logoTexture, String resourcePackPath, int background, int logo,
    int barBorder, int barBackground, int bar, boolean dark) {

    public static Properties read(File file) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            FMLLog.info("Could not read %s, using splash defaults", file);
        }
        return properties;
    }

    public static SplashTheme from(Properties settings) {
        if (settings.putIfAbsent("modernSplashThemeVersion", "1") == null
            && "textures/gui/title/mojang.png".equals(settings.getProperty("logoTexture"))
            && "0xFFFFFF".equalsIgnoreCase(settings.getProperty("background"))
            && "0xCB3D35".equalsIgnoreCase(settings.getProperty("bar"))
            && "0xC0C0C0".equalsIgnoreCase(settings.getProperty("barBorder"))
            && "0xFFFFFF".equalsIgnoreCase(settings.getProperty("barBackground"))) {
            // Migrate the stock Forge palette as a unit. Subsequent edits are always explicit.
            settings.remove("logoTexture");
            settings.remove("background");
            settings.remove("bar");
            settings.remove("barBorder");
            settings.remove("barBackground");
        }
        LocalTime time = LocalTime.now();
        int now = time.getHour() * 100 + time.getMinute();
        int start = Integer.decode(setting(settings, "darkStartTime", "2300"));
        int end = Integer.decode(setting(settings, "darkEndTime", "600"));
        boolean dark = Boolean.parseBoolean(setting(settings, "darkModeOnly", "false"))
            || (end >= start ? now >= start && now < end : now >= start || now <= end);
        return new SplashTheme(
            new ResourceLocation(setting(settings, "logoTexture", "modernsplash:textures/gui/title/mojang.png")),
            setting(settings, "resourcePackPath", "resources"),
            color(settings, "background", "0xEF323D", "0x202020", dark),
            color(settings, "logo", "0xFFFFFF", "0x999999", dark),
            color(settings, "barBorder", "0xFFFFFF", "0x4E4E4E", dark),
            color(settings, "barBackground", "0xEF323D", "0x202020", dark),
            color(settings, "bar", "0xFFFFFF", "0x4E4E4E", dark),
            dark);
    }

    private static int color(Properties settings, String name, String day, String night, boolean dark) {
        String dayColor = setting(settings, name, day);
        String nightColor = setting(settings, name + "Dark", night);
        return Integer.decode(dark ? nightColor : dayColor);
    }

    private static String setting(Properties settings, String name, String fallback) {
        String value = settings.getProperty(name, fallback);
        settings.setProperty(name, value);
        return value;
    }
}
