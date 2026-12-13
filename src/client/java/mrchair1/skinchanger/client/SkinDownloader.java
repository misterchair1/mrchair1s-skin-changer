package mrchair1.skinchanger.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

/**
 * Asynchronous skin and cape downloader supporting Mojang username lookups
 * and direct HTTP(S) PNG URLs, with strict pre-save image validation and safe filename handling.
 */
public class SkinDownloader {
    public enum AssetType {
        SKIN,
        CAPE
    }

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final int MAX_DOWNLOAD_BYTES = 2 * 1024 * 1024; // 2 MiB hard cap
    private static final int MAX_FILENAME_BASE_LENGTH = 64;
    private static final String USER_AGENT = resolveUserAgent();

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final Set<String> RESERVED_WINDOWS_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    );

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static String resolveUserAgent() {
        String version = FabricLoader.getInstance()
                .getModContainer(MrChair1SSkinChanger.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .filter(v -> v != null && !v.isBlank())
                .orElse("2.0.0");
        return "MrChair1sSkinChanger/" + version;
    }

    @FunctionalInterface
    public interface DownloadSuccessCallback {
        void onSuccess(String finalName, boolean wasRenamed);
    }

    /**
     * Backward-compatible convenience entry point for downloading a skin without a custom filename.
     */
    public static void downloadSkin(String input, DownloadSuccessCallback onSuccess, Consumer<String> onFail) {
        downloadAsset(AssetType.SKIN, input, "", () -> false, onSuccess, onFail);
    }

    /**
     * Asynchronously fetches, validates, and saves a skin or cape from a Mojang username or HTTP(S) URL.
     * Collisions are handled safely by appending an incrementing suffix ({@code _1}, {@code _2}, ...).
     */
    public static void downloadAsset(
            AssetType type,
            String rawSource,
            String rawCustomFilename,
            BooleanSupplier isCancelled,
            DownloadSuccessCallback onSuccess,
            Consumer<String> onFail
    ) {
        AssetType assetType = type != null ? type : AssetType.SKIN;
        String source = rawSource != null ? rawSource.trim() : "";
        String customNameInput = rawCustomFilename != null ? rawCustomFilename.trim() : "";
        BooleanSupplier cancelled = isCancelled != null ? isCancelled : () -> false;

        if (source.isEmpty()) {
            notifyFailure(cancelled, onFail, "Please enter a username or PNG URL.");
            return;
        }

        // Validate custom filename upfront before making any network calls
        String validatedCustomBase = null;
        if (!customNameInput.isEmpty()) {
            validatedCustomBase = sanitizeBaseFilename(customNameInput);
            if (validatedCustomBase == null) {
                notifyFailure(cancelled, onFail, "Invalid filename. Avoid special characters or dot-only names.");
                return;
            }
        }

        final String customBase = validatedCustomBase;
        CompletableFuture.runAsync(() -> {
            try {
                if (cancelled.getAsBoolean()) return;

                String resolvedImageUrl;
                String derivedBaseName;

                String lowerSource = source.toLowerCase(Locale.ROOT);
                if (lowerSource.startsWith("http://") || lowerSource.startsWith("https://")) {
                    URI uri = parseAndValidateHttpUri(source);
                    resolvedImageUrl = uri.toString();
                    derivedBaseName = deriveBaseNameFromUri(uri, assetType);
                } else if (source.contains("://")) {
                    throw new FetchException("Only http:// and https:// URLs are supported.");
                } else {
                    if (!USERNAME_PATTERN.matcher(source).matches()) {
                        throw new FetchException("Invalid Minecraft username (1-16 letters, numbers, or _).");
                    }
                    ProfileTextureResult lookup = resolveProfileTexture(source, assetType, cancelled);
                    resolvedImageUrl = lookup.textureUrl();
                    derivedBaseName = sanitizeBaseFilename(lookup.canonicalUsername());
                    if (derivedBaseName == null) {
                        derivedBaseName = sanitizeBaseFilename(source);
                    }
                    if (derivedBaseName == null) {
                        derivedBaseName = fallbackBaseName(assetType);
                    }
                }

                if (cancelled.getAsBoolean()) return;

                byte[] imageBytes = downloadImageBytes(resolvedImageUrl, cancelled);
                if (cancelled.getAsBoolean()) return;

                validateImageBytes(assetType, imageBytes);
                if (cancelled.getAsBoolean()) return;

                String finalBase = customBase != null ? customBase : derivedBaseName;
                String fileName = finalBase + ".png";

                SkinManager.UniqueTargetResult targetResult = assetType == AssetType.CAPE
                        ? CapeManager.resolveUniqueTarget(fileName)
                        : SkinManager.resolveUniqueTarget(fileName);
                Path targetPath = targetResult.path();
                if (targetPath.getParent() != null) {
                    Files.createDirectories(targetPath.getParent());
                }

                if (cancelled.getAsBoolean()) return;

                Files.write(targetPath, imageBytes);

                // Automatically upgrade legacy 64x32 skins right after download
                if (assetType == AssetType.SKIN) {
                    LegacySkinConverter.checkAndConvert(targetPath.toFile());
                }

                String savedFileName = targetPath.getFileName().toString();
                boolean wasRenamed = targetResult.wasRenamed();

                Minecraft.getInstance().execute(() -> {
                    if (!cancelled.getAsBoolean() && onSuccess != null) {
                        onSuccess.onSuccess(savedFileName, wasRenamed);
                    }
                });
            } catch (CancelledException ignored) {
                // Request was cancelled by closing the modal; abort silently
            } catch (FetchException e) {
                notifyFailure(cancelled, onFail, e.getMessage());
            } catch (HttpTimeoutException e) {
                LOGGER.warn("Timed out while fetching {}: {}", assetType, source, e);
                notifyFailure(cancelled, onFail, "Request timed out. Please try again.");
            } catch (IOException e) {
                LOGGER.warn("Network/IO error while fetching {}: {}", assetType, source, e);
                notifyFailure(cancelled, onFail, "Network error. Check your connection and try again.");
            } catch (Exception e) {
                LOGGER.error("Unexpected error while fetching {}: {}", assetType, source, e);
                String msg = e.getMessage();
                notifyFailure(cancelled, onFail, (msg != null && !msg.isBlank()) ? msg : "Download failed.");
            }
        });
    }

    private static void notifyFailure(BooleanSupplier cancelled, Consumer<String> onFail, String message) {
        Minecraft.getInstance().execute(() -> {
            if (!cancelled.getAsBoolean() && onFail != null) {
                onFail.accept(message);
            }
        });
    }

    // --- MOJANG USERNAME LOOKUP ---

    private record ProfileTextureResult(String canonicalUsername, String textureUrl) {}

    private static ProfileTextureResult resolveProfileTexture(
            String username,
            AssetType assetType,
            BooleanSupplier cancelled
    ) throws IOException, InterruptedException {
        String encodedUser = URLEncoder.encode(username, StandardCharsets.UTF_8);

        // 1. Resolve username -> UUID (primary minecraftservices endpoint, fallback to api.mojang.com)
        HttpResponse<String> lookupResp = sendJsonGetWithFallback(
                "https://api.minecraftservices.com/minecraft/profile/lookup/name/" + encodedUser,
                "https://api.mojang.com/users/profiles/minecraft/" + encodedUser,
                cancelled
        );

        int status = lookupResp.statusCode();
        if (status == 429) {
            throw new FetchException("Rate limited by Mojang. Please wait and try again.");
        }
        if (status == 404 || status == 204) {
            throw new FetchException("Player '" + username + "' not found.");
        }
        if (status != 200 || lookupResp.body() == null || lookupResp.body().isBlank()) {
            throw new FetchException("Failed to look up player (HTTP " + status + ").");
        }

        JsonObject lookupJson = parseJsonObject(lookupResp.body(), "Unexpected response from Mojang API.");
        String uuid = getStringField(lookupJson, "id");
        if (uuid == null || uuid.isBlank()) {
            throw new FetchException("Player '" + username + "' not found.");
        }
        String canonicalName = getStringField(lookupJson, "name");
        if (canonicalName == null || canonicalName.isBlank()) {
            canonicalName = username;
        }

        if (cancelled.getAsBoolean()) throw new CancelledException();

        // 2. Fetch signed profile properties from sessionserver
        HttpResponse<String> profileResp = sendStringGet(
                "https://sessionserver.mojang.com/session/minecraft/profile/" + uuid,
                cancelled
        );
        int profileStatus = profileResp.statusCode();
        if (profileStatus == 429) {
            throw new FetchException("Rate limited by Mojang. Please wait and try again.");
        }
        if (profileStatus == 404 || profileStatus == 204) {
            throw new FetchException("Player profile could not be loaded.");
        }
        if (profileStatus != 200 || profileResp.body() == null || profileResp.body().isBlank()) {
            throw new FetchException("Failed to fetch player profile (HTTP " + profileStatus + ").");
        }

        JsonObject profileJson = parseJsonObject(profileResp.body(), "Invalid profile data from Mojang.");
        String base64Textures = findTexturesPropertyValue(profileJson);
        if (base64Textures == null || base64Textures.isBlank()) {
            throw new FetchException(assetType == AssetType.CAPE
                    ? "This player does not have a cape equipped."
                    : "This player does not have a custom skin.");
        }

        String decodedJson;
        try {
            decodedJson = new String(Base64.getDecoder().decode(base64Textures), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new FetchException("Failed to decode player texture metadata.");
        }

        JsonObject texturePayload = parseJsonObject(decodedJson, "Invalid texture metadata from Mojang.");
        JsonObject texturesObj = texturePayload.has("textures") && texturePayload.get("textures").isJsonObject()
                ? texturePayload.getAsJsonObject("textures")
                : null;
        if (texturesObj == null) {
            throw new FetchException(assetType == AssetType.CAPE
                    ? "This player does not have a cape equipped."
                    : "This player does not have a custom skin.");
        }

        String key = assetType == AssetType.CAPE ? "CAPE" : "SKIN";
        if (!texturesObj.has(key) || !texturesObj.get(key).isJsonObject()) {
            throw new FetchException(assetType == AssetType.CAPE
                    ? "This player does not have a cape equipped."
                    : "This player does not have a custom skin.");
        }

        String textureUrl = getStringField(texturesObj.getAsJsonObject(key), "url");
        if (textureUrl == null || textureUrl.isBlank()) {
            throw new FetchException(assetType == AssetType.CAPE
                    ? "This player does not have a cape equipped."
                    : "This player does not have a custom skin.");
        }

        // Validate resolved URL before downloading
        URI resolvedUri = parseAndValidateHttpUri(textureUrl);
        return new ProfileTextureResult(canonicalName, resolvedUri.toString());
    }

    private static HttpResponse<String> sendJsonGetWithFallback(
            String primaryUrl,
            String fallbackUrl,
            BooleanSupplier cancelled
    ) throws IOException, InterruptedException {
        try {
            HttpResponse<String> primary = sendStringGet(primaryUrl, cancelled);
            int code = primary.statusCode();
            if (code == 200 || code == 429) {
                return primary;
            }
            if (cancelled.getAsBoolean()) throw new CancelledException();
            // Fallback on 404/204/5xx in case primary endpoint is temporarily unavailable
            return sendStringGet(fallbackUrl, cancelled);
        } catch (IOException primaryEx) {
            if (cancelled.getAsBoolean()) throw new CancelledException();
            LOGGER.debug("Primary Mojang lookup failed ({}), trying fallback endpoint.", primaryEx.getMessage());
            return sendStringGet(fallbackUrl, cancelled);
        }
    }

    private static HttpResponse<String> sendStringGet(String url, BooleanSupplier cancelled)
            throws IOException, InterruptedException {
        if (cancelled.getAsBoolean()) throw new CancelledException();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String findTexturesPropertyValue(JsonObject profileJson) {
        if (!profileJson.has("properties") || !profileJson.get("properties").isJsonArray()) {
            return null;
        }
        JsonArray properties = profileJson.getAsJsonArray("properties");
        for (JsonElement element : properties) {
            if (!element.isJsonObject()) continue;
            JsonObject prop = element.getAsJsonObject();
            String name = getStringField(prop, "name");
            if ("textures".equals(name)) {
                return getStringField(prop, "value");
            }
        }
        return null;
    }

    private static JsonObject parseJsonObject(String raw, String errorMessage) {
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (el != null && el.isJsonObject()) {
                return el.getAsJsonObject();
            }
        } catch (Exception ignored) {
        }
        throw new FetchException(errorMessage);
    }

    private static String getStringField(JsonObject obj, String field) {
        if (obj == null || !obj.has(field)) {
            return null;
        }
        JsonElement el = obj.get(field);
        return (el != null && el.isJsonPrimitive()) ? el.getAsString() : null;
    }

    // --- URL & BINARY DOWNLOAD ---

    private static URI parseAndValidateHttpUri(String rawUrl) {
        URI uri;
        try {
            uri = URI.create(rawUrl);
        } catch (IllegalArgumentException e) {
            throw new FetchException("Invalid URL format.");
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new FetchException("Only http:// and https:// URLs are supported.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new FetchException("Invalid URL host.");
        }
        return uri;
    }

    private static byte[] downloadImageBytes(String url, BooleanSupplier cancelled)
            throws IOException, InterruptedException {
        if (cancelled.getAsBoolean()) throw new CancelledException();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/*;q=0.8,*/*;q=0.5")
                .GET()
                .build();

        HttpResponse<InputStream> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 404) {
                throw new FetchException("Image not found (HTTP 404).");
            }
            if (status == 429) {
                throw new FetchException("Rate limited by server (HTTP 429). Try again shortly.");
            }
            if (status == 403) {
                throw new FetchException("Access denied by server (HTTP 403).");
            }
            if (status != 200) {
                throw new FetchException("Download failed (HTTP " + status + ").");
            }

            long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (contentLength > MAX_DOWNLOAD_BYTES) {
                throw new FetchException("File is too large (max 2 MB).");
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream(
                    contentLength > 0 ? (int) Math.min(contentLength, 65536) : 8192);
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = body.read(buffer)) != -1) {
                if (cancelled.getAsBoolean()) {
                    throw new CancelledException();
                }
                total += read;
                if (total > MAX_DOWNLOAD_BYTES) {
                    throw new FetchException("File is too large (max 2 MB).");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    // --- IMAGE VALIDATION ---

    private static void validateImageBytes(AssetType assetType, byte[] bytes) {
        if (bytes == null || bytes.length < PNG_SIGNATURE.length) {
            throw new FetchException("Downloaded file is not a valid PNG image.");
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (bytes[i] != PNG_SIGNATURE[i]) {
                throw new FetchException("Downloaded file is not a valid PNG image.");
            }
        }

        try (NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes))) {
            int width = img.getWidth();
            int height = img.getHeight();

            if (assetType == AssetType.CAPE) {
                String capeError = CapeManager.validateCapeDimensions(width, height);
                if (capeError != null) {
                    throw new FetchException(capeError);
                }
            } else {
                String skinError = validateSkinDimensions(width, height);
                if (skinError != null) {
                    throw new FetchException(skinError);
                }
            }
        } catch (FetchException e) {
            throw e;
        } catch (Exception e) {
            throw new FetchException("Downloaded file is not a readable PNG image.");
        }
    }

    /**
     * Validates skin dimensions consistent with {@link SkinManager} and {@link LegacySkinConverter}:
     * standard 64x64, legacy 64x32, and HD 128x128 / 128x64.
     */
    public static String validateSkinDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            return "Invalid skin image.";
        }
        if (width > 128 || height > 128) {
            return "Skin image too big! (Max 128x128)";
        }
        boolean validStandard = (width == 64 && (height == 64 || height == 32));
        boolean validHd = (width == 128 && (height == 128 || height == 64));
        if (!validStandard && !validHd) {
            return "Invalid skin size (" + width + "x" + height + "). Use 64x64, 64x32, or 128x128.";
        }
        return null;
    }

    // --- FILENAME SANITIZATION ---

    private static String deriveBaseNameFromUri(URI uri, AssetType assetType) {
        String path = uri.getRawPath();
        if (path != null && !path.isBlank()) {
            int lastSlash = path.lastIndexOf('/');
            String segment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
            if (!segment.isBlank()) {
                try {
                    segment = URLDecoder.decode(segment, StandardCharsets.UTF_8);
                } catch (IllegalArgumentException ignored) {
                }
                String sanitized = sanitizeBaseFilename(segment);
                if (sanitized != null) {
                    return sanitized;
                }
            }
        }
        return fallbackBaseName(assetType);
    }

    private static String fallbackBaseName(AssetType assetType) {
        String prefix = assetType == AssetType.CAPE ? "downloaded_cape_" : "downloaded_skin_";
        return prefix + System.currentTimeMillis();
    }

    /**
     * Strips path separators, OS-illegal/control characters, and redundant {@code .png} suffix.
     * Returns {@code null} if the resulting name is empty, dot-only, or a reserved OS device name.
     */
    public static String sanitizeBaseFilename(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        // Strip path separators, OS-invalid filename characters, and control characters
        cleaned = cleaned.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "");
        cleaned = cleaned.trim();

        // Strip one or more redundant trailing .png extensions (case-insensitive)
        while (cleaned.toLowerCase(Locale.ROOT).endsWith(".png")) {
            cleaned = cleaned.substring(0, cleaned.length() - 4).trim();
        }

        // Remove leading/trailing dots and whitespace so dot-only or hidden-dot names are rejected/cleaned
        while (cleaned.startsWith(".") || cleaned.startsWith(" ")) {
            cleaned = cleaned.substring(1);
        }
        while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }

        if (cleaned.isEmpty()) {
            return null;
        }

        if (cleaned.length() > MAX_FILENAME_BASE_LENGTH) {
            cleaned = cleaned.substring(0, MAX_FILENAME_BASE_LENGTH).trim();
            while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
                cleaned = cleaned.substring(0, cleaned.length() - 1);
            }
        }

        if (cleaned.isEmpty() || RESERVED_WINDOWS_NAMES.contains(cleaned.toUpperCase(Locale.ROOT))) {
            return null;
        }

        return cleaned;
    }

    private static final class FetchException extends RuntimeException {
        FetchException(String message) {
            super(message);
        }
    }

    private static final class CancelledException extends RuntimeException {
        CancelledException() {
            super(null, null, false, false);
        }
    }
}
