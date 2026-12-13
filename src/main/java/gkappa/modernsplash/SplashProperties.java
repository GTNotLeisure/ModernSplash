package gkappa.modernsplash;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.common.FMLLog;

public class SplashProperties {

    private SplashProperties() {}

    private static final Pattern CLOCK = Pattern.compile("(?:[01]?[0-9]|2[0-3])?[0-5][0-9]|[0-9]");

    public static final Map<String, String> DEFAULTS = defaults();

    private static Map<String, String> defaults() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("enabled", "true");
        values.put("enableTimer", "true");
        values.put("timeOnMainMenu", "true");
        values.put("showMemory", "true");
        values.put("showArchFixMemory", "true");
        values.put("showTotalMemoryLine", "false");
        values.put("forgeLogo", "false");
        values.put("rotate", "false");
        values.put("logoOffset", "0");
        values.put("darkModeOnly", "false");
        values.put("darkStartTime", "2300");
        values.put("darkEndTime", "600");
        values.put("background", "0xEF323D");
        values.put("logo", "0xFFFFFF");
        values.put("font", "0xFFFFFF");
        values.put("barBorder", "0xFFFFFF");
        values.put("barBackground", "0xEF323D");
        values.put("bar", "0xFFFFFF");
        values.put("memoryGood", "0x337D23");
        values.put("memoryWarn", "0x337D23");
        values.put("memoryLow", "0x337D23");
        values.put("backgroundDark", "0x202020");
        values.put("logoDark", "0x999999");
        values.put("fontDark", "0x606060");
        values.put("barBorderDark", "0x4E4E4E");
        values.put("barBackgroundDark", "0x202020");
        values.put("barDark", "0x4E4E4E");
        values.put("memoryGoodDark", "0x4E4E4E");
        values.put("memoryWarnDark", "0x4E4E4E");
        values.put("memoryLowDark", "0x4E4E4E");
        values.put("logoTexture", "modernsplash:textures/gui/title/mojang.png");
        values.put("fontTexture", "textures/font/ascii.png");
        values.put("forgeTexture", "fml:textures/gui/forge.gif");
        values.put("resourcePackPath", "resources");
        return Collections.unmodifiableMap(values);
    }

    public static boolean valid(String key, String value) {
        if (value.isEmpty()) return false;
        if (key.equals("darkStartTime") || key.equals("darkEndTime")) return CLOCK.matcher(value)
            .matches();
        try {
            if (DEFAULTS.get(key)
                .startsWith("0x")) {
                int rgb = Integer.decode(value);
                return rgb >= 0 && rgb <= 0xFFFFFF;
            }
            if (key.equals("logoOffset")) Integer.decode(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static File file() {
        return new File(Minecraft.getMinecraft().mcDataDir, "config/splash.properties");
    }

    public static Properties read() {
        return read(file());
    }

    public static Properties read(File file) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            FMLLog.info("Could not read %s, using splash defaults", file);
        }
        complete(properties);
        return properties;
    }

    public static void complete(Properties settings) {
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
        DEFAULTS.forEach(settings::putIfAbsent);
    }

    public static void save(Properties settings) throws IOException {
        Path target = file().toPath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "splash", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                settings.store(writer, "Splash screen properties");
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
