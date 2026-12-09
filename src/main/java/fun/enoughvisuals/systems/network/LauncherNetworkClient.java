package fun.enoughvisuals.systems.network;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Local-only credential helper for optional FunTime Events SDK access.
 * Legacy enoughvisuals.fun backend sync has been removed.
 */
public final class LauncherNetworkClient {
    public static final String FUNTIME_EVENTS_BASE_URL = "https://api.funtimeevents.net";
    private static final String FUNTIME_KEY_ENV = "ENOUGHVISUALS_FUNTIME_EVENTS_API_KEY";
    private static final String FUNTIME_KEY_PROPERTY = "enoughvisuals.funtimeEvents.apiKey";
    private static final Pattern FUNTIME_HOST = Pattern.compile("^(?:[a-z0-9-]+\\.)*funtime\\.su$");

    private LauncherNetworkClient() {
    }

    public static String funtimeEventsApiKey(String serverHost) throws Exception {
        String host = serverHost == null ? "" : serverHost.trim().toLowerCase(Locale.ROOT);
        if (!FUNTIME_HOST.matcher(host).matches()) {
            throw new IllegalArgumentException("FunTime Events requires a supported FunTime host");
        }

        String key = firstNonBlank(
                System.getenv(FUNTIME_KEY_ENV),
                firstNonBlank(System.getProperty(FUNTIME_KEY_PROPERTY), readLocalKeyFile()));
        if (key.isBlank()) {
            throw new IllegalStateException(
                    "FunTime Events key is missing; set " + FUNTIME_KEY_ENV
                            + " or -D" + FUNTIME_KEY_PROPERTY);
        }
        return validateFuntimeKey(key);
    }

    private static String validateFuntimeKey(String raw) {
        String key = raw == null ? "" : raw.trim();
        if (!key.startsWith("sk-fte-") || key.length() < 16 || key.length() > 1024) {
            throw new IllegalStateException("FunTime Events credential has an invalid format");
        }
        return key;
    }

    private static String readLocalKeyFile() {
        try {
            Path path = FabricLoader.getInstance().getGameDir().resolve("enoughvisuals-dev.properties");
            if (!Files.isRegularFile(path)) return "";
            Properties properties = new Properties();
            try (InputStream input = Files.newInputStream(path)) {
                properties.load(input);
            }
            return properties.getProperty("funtime.events.api-key", "").trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) return first;
        return second == null ? "" : second;
    }
}
