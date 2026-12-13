package gkappa.modernsplash;

import java.util.Properties;

import net.minecraft.util.ResourceLocation;

import com.github.bsideup.jabel.Desugar;

@Desugar
public record SplashConfig(SplashTheme theme, boolean enabled, boolean enableTimer, boolean timeOnMainMenu,
    boolean showMemory, boolean showArchFixMemory, boolean showTotalMemoryLine, boolean forgeLogo, boolean rotate,
    int logoOffset, ResourceLocation fontTexture, ResourceLocation forgeTexture, int font, int memoryGood,
    int memoryWarn, int memoryLow) {

    public static SplashConfig from(Properties settings) {
        SplashTheme theme = SplashTheme.from(settings);
        String suffix = theme.dark() ? "Dark" : "";
        return new SplashConfig(
            theme,
            Boolean.parseBoolean(settings.getProperty("enabled")),
            Boolean.parseBoolean(settings.getProperty("enableTimer")),
            Boolean.parseBoolean(settings.getProperty("timeOnMainMenu")),
            Boolean.parseBoolean(settings.getProperty("showMemory")),
            Boolean.parseBoolean(settings.getProperty("showArchFixMemory")),
            Boolean.parseBoolean(settings.getProperty("showTotalMemoryLine")),
            Boolean.parseBoolean(settings.getProperty("forgeLogo")),
            Boolean.parseBoolean(settings.getProperty("rotate")),
            Integer.decode(settings.getProperty("logoOffset")),
            new ResourceLocation(settings.getProperty("fontTexture")),
            new ResourceLocation(settings.getProperty("forgeTexture")),
            Integer.decode(settings.getProperty("font" + suffix)),
            Integer.decode(settings.getProperty("memoryGood" + suffix)),
            Integer.decode(settings.getProperty("memoryWarn" + suffix)),
            Integer.decode(settings.getProperty("memoryLow" + suffix)));
    }
}
