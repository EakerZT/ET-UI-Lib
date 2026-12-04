package xyz.eaker.etuilib.neoforge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.eaker.etuilib.render.TextureSpec;
import xyz.eaker.etuilib.render.UITheme;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Resource-pack theme loader listening to Minecraft client resource reloads (F3+T).
 * Scans {@code assets/<namespace>/et_themes/<id>.json} and registers/overrides {@link UITheme}s
 * with parent inheritance, texture overrides, and multiplicative ARGB tinting.
 */
public final class ThemeManager implements ResourceManagerReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ThemeManager.class);
    public static final Identifier LISTENER_ID = Identifier.fromNamespaceAndPath(ETUILibMod.MOD_ID, "themes");
    public static final ThemeManager INSTANCE = new ThemeManager();
    private static final String FOLDER = "et_themes";

    private ThemeManager() {}

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        UITheme.resetToBuiltins();
        Map<String, JsonObject> rawThemes = new LinkedHashMap<>();

        Map<Identifier, Resource> resources = resourceManager.listResources(
                FOLDER,
                id -> id.getPath().endsWith(".json")
        );

        for (Map.Entry<Identifier, Resource> entry : resources.entrySet()) {
            Identifier loc = entry.getKey();
            String path = loc.getPath();
            String fileName = path.substring(FOLDER.length() + 1, path.length() - ".json".length());
            String themeId = loc.getNamespace().equals(ETUILibMod.MOD_ID)
                    ? fileName
                    : loc.getNamespace() + ":" + fileName;
            try (var reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed.isJsonObject()) {
                    rawThemes.put(themeId, parsed.getAsJsonObject());
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to parse ET-UILib theme JSON {}: {}", loc, e.getMessage());
            }
        }

        Set<String> resolving = new HashSet<>();
        for (String themeId : rawThemes.keySet()) {
            resolveAndRegister(themeId, rawThemes, resolving);
        }
    }

    private UITheme resolveAndRegister(String themeId, Map<String, JsonObject> rawThemes, Set<String> resolving) {
        JsonObject json = rawThemes.get(themeId);
        if (json == null) {
            return UITheme.get(themeId);
        }
        if (!resolving.add(themeId)) {
            LOGGER.warn("Detected cyclic theme inheritance involving '{}'", themeId);
            return UITheme.VANILLA;
        }
        try {
            String parentId = json.has("parent") && json.get("parent").isJsonPrimitive()
                    ? json.get("parent").getAsString()
                    : "vanilla";
            UITheme parent = rawThemes.containsKey(parentId) && !parentId.equals(themeId)
                    ? resolveAndRegister(parentId, rawThemes, resolving)
                    : UITheme.get(parentId);
            if (parent == null) {
                parent = UITheme.VANILLA;
            }

            String displayName = json.has("name") ? json.get("name").getAsString() : themeId;
            UITheme.Builder builder = UITheme.builder(themeId, displayName).parent(parent);

            if (json.has("panelTint")) {
                builder.tintPanelGroup(parseColor(json.get("panelTint").getAsString(), 0xFFFFFFFF));
            }
            if (json.has("tints") && json.get("tints").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("tints").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        builder.tint(e.getKey(), parseColor(e.getValue().getAsString(), 0xFFFFFFFF));
                    }
                }
            }
            if (json.has("textures") && json.get("textures").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("textures").entrySet()) {
                    if (e.getValue().isJsonNull()) {
                        builder.texture(e.getKey(), null);
                    } else if (e.getValue().isJsonObject()) {
                        TextureSpec spec = parseTextureSpec(e.getValue().getAsJsonObject());
                        if (spec != null) {
                            builder.texture(e.getKey(), spec);
                        }
                    }
                }
            }
            if (json.has("colors") && json.get("colors").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("colors").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        builder.colorByName(e.getKey(), parseColor(e.getValue().getAsString(), 0xFFFFFFFF));
                    }
                }
            }

            UITheme built = builder.build();
            UITheme.register(built);
            return built;
        } finally {
            resolving.remove(themeId);
        }
    }

    private static TextureSpec parseTextureSpec(JsonObject obj) {
        if (obj.has("sprite")) {
            return TextureSpec.sprite(obj.get("sprite").getAsString());
        }
        if (!obj.has("id")) return null;
        String id = obj.get("id").getAsString();
        int tw = obj.has("w") ? obj.get("w").getAsInt() : (obj.has("texW") ? obj.get("texW").getAsInt() : 16);
        int th = obj.has("h") ? obj.get("h").getAsInt() : (obj.has("texH") ? obj.get("texH").getAsInt() : 16);
        int u = obj.has("u") ? obj.get("u").getAsInt() : 0;
        int v = obj.has("v") ? obj.get("v").getAsInt() : 0;
        int uw = obj.has("uW") ? obj.get("uW").getAsInt() : tw;
        int vh = obj.has("vH") ? obj.get("vH").getAsInt() : th;

        if (obj.has("border") || obj.has("borderLeft") || obj.has("borderTop") || obj.has("borderRight") || obj.has("borderBottom")) {
            int def = obj.has("border") ? obj.get("border").getAsInt() : 0;
            int bl = obj.has("borderLeft") ? obj.get("borderLeft").getAsInt() : def;
            int bt = obj.has("borderTop") ? obj.get("borderTop").getAsInt() : def;
            int br = obj.has("borderRight") ? obj.get("borderRight").getAsInt() : def;
            int bb = obj.has("borderBottom") ? obj.get("borderBottom").getAsInt() : def;
            boolean tiled = obj.has("tiled") && obj.get("tiled").getAsBoolean();
            return TextureSpec.nineSlice(id, tw, th, u, v, uw, vh, bl, bt, br, bb, tiled);
        }
        return TextureSpec.uv(id, tw, th, u, v, uw, vh);
    }

    public static int parseColor(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        try {
            if (s.length() == 6) {
                return 0xFF000000 | Integer.parseUnsignedInt(s, 16);
            }
            if (s.length() == 8) {
                return Integer.parseUnsignedInt(s, 16);
            }
        } catch (NumberFormatException ignored) {}
        return fallback;
    }
}
