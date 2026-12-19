package com.sakan.property.storage;

import com.sakan.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Remote object storage backed by a private Supabase Storage bucket via its REST API.
 * Enabled when {@code app.images.storage=supabase}.
 */
@Component
@ConditionalOnProperty(name = "app.images.storage", havingValue = "supabase")
public class SupabaseImageStorage implements ImageStorage {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[0-9a-fA-F-]{36}-(full|thumb)\\.jpg$");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient;
    private final String baseUrl;
    private final String serviceRoleKey;
    private final String bucket;

    @Autowired
    public SupabaseImageStorage(
            @Value("${app.images.supabase.url:}") String supabaseUrl,
            @Value("${app.images.supabase.service-role-key:}") String serviceRoleKey,
            @Value("${app.images.supabase.bucket:property-images}") String bucket) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                supabaseUrl, serviceRoleKey, bucket);
    }

    SupabaseImageStorage(HttpClient httpClient, String supabaseUrl, String serviceRoleKey, String bucket) {
        if (supabaseUrl == null || supabaseUrl.isBlank()) {
            throw new IllegalStateException("SUPABASE_URL must be set when IMAGE_STORAGE_TYPE=supabase");
        }
        if (serviceRoleKey == null || serviceRoleKey.isBlank()) {
            throw new IllegalStateException("SUPABASE_SERVICE_ROLE_KEY must be set when IMAGE_STORAGE_TYPE=supabase");
        }
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("SUPABASE_STORAGE_BUCKET must be set when IMAGE_STORAGE_TYPE=supabase");
        }
        this.httpClient = httpClient;
        this.baseUrl = stripTrailingSlashes(supabaseUrl.trim());
        this.serviceRoleKey = serviceRoleKey.trim();
        this.bucket = bucket.trim();
    }

    @Override
    public String save(UUID id, String variant, byte[] bytes) throws IOException {
        if (!"full".equals(variant) && !"thumb".equals(variant)) {
            throw new IllegalArgumentException("Invalid image variant");
        }
        String key = id + "-" + variant + ".jpg";
        HttpRequest request = authorizedRequest(objectUri(key))
                .header("Content-Type", "image/jpeg")
                .header("x-upsert", "true")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        HttpResponse<byte[]> response = send(request, "upload image " + key);
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw new IOException("Supabase upload failed with status " + status + " for " + key);
        }
        return key;
    }

    @Override
    public byte[] load(String key) throws IOException {
        validateKey(key);
        HttpRequest request = authorizedRequest(objectUri(key))
                .GET()
                .build();
        HttpResponse<byte[]> response = send(request, "download image " + key);
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return response.body();
        }
        if (isNotFound(status, response.body())) {
            throw new ResourceNotFoundException("Image not found");
        }
        throw new IOException("Supabase download failed with status " + status + " for " + key);
    }

    @Override
    public void delete(String key) throws IOException {
        validateKey(key);
        HttpRequest request = authorizedRequest(objectUri(key))
                .DELETE()
                .build();
        HttpResponse<byte[]> response = send(request, "delete image " + key);
        int status = response.statusCode();
        if ((status >= 200 && status < 300) || isNotFound(status, response.body())) {
            return;
        }
        throw new IOException("Supabase delete failed with status " + status + " for " + key);
    }

    @Override
    public Path resolve(String key) {
        throw new UnsupportedOperationException("Remote Supabase storage does not expose a local filesystem path");
    }

    private HttpRequest.Builder authorizedRequest(URI uri) {
        return HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey);
    }

    private URI objectUri(String key) {
        return URI.create(baseUrl + "/storage/v1/object/" + bucket + "/" + key);
    }

    private HttpResponse<byte[]> send(HttpRequest request, String action) throws IOException {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while attempting to " + action, ex);
        }
    }

    private static void validateKey(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid image key");
        }
    }

    private static boolean isNotFound(int status, byte[] body) {
        if (status == 404) {
            return true;
        }
        if (status == 400 && body != null) {
            String text = new String(body, StandardCharsets.UTF_8);
            return text.contains("404") || text.contains("not_found") || text.contains("Object not found");
        }
        return false;
    }

    private static String stripTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
