package gkappa.modernsplash;

import java.io.File;
import java.time.LocalTime;
import java.util.Properties;

import net.minecraft.util.ResourceLocation;

import com.github.bsideup.jabel.Desugar;

@Desugar
public record SplashTheme(ResourceLocation logoTexture, String resourcePackPath, int background, int logo,
    int barBorder, int barBackground, int bar, boolean dark) {

    public static Properties read(File file) {
        return SplashProperties.read(file);
    }

    public static SplashTheme from(Properties settings) {
        SplashProperties.complete(settings);
        LocalTime time = LocalTime.now();
        int now = time.getHour() * 100 + time.getMinute();
        int start = Integer.parseInt(settings.getProperty("darkStartTime"));
        int end = Integer.parseInt(settings.getProperty("darkEndTime"));
        boolean dark = Boolean.parseBoolean(settings.getProperty("darkModeOnly"))
            || (end >= start ? now >= start && now < end : now >= start || now < end);
        String suffix = dark ? "Dark" : "";
        return new SplashTheme(
            new ResourceLocation(settings.getProperty("logoTexture")),
            settings.getProperty("resourcePackPath"),
            Integer.decode(settings.getProperty("background" + suffix)),
            Integer.decode(settings.getProperty("logo" + suffix)),
            Integer.decode(settings.getProperty("barBorder" + suffix)),
            Integer.decode(settings.getProperty("barBackground" + suffix)),
            Integer.decode(settings.getProperty("bar" + suffix)),
            dark);
    }
}
