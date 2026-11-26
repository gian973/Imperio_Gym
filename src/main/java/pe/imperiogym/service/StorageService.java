package pe.imperiogym.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class StorageService {

    private final String url, key, bucket;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    public record Upload(String path, String name, String type, long size) {}

    public StorageService(
        @Value("${storage.url}") String url,
        @Value("${storage.key}") String key,
        @Value("${storage.bucket}") String bucket
    ) {
        this.url = url.replaceAll("/+$", "");
        this.key = key;
        this.bucket = bucket;
    }

    private void configured() {
        if (
            !url.startsWith("https://") || key.isBlank() || !bucket.matches("[a-zA-Z0-9_-]+")
        ) throw new IllegalArgumentException(
            "El almacenamiento privado aún no está configurado. No se envió la solicitud. Puedes enviarla sin adjunto."
        );
    }

    private HttpRequest.Builder request(String path) {
        configured();
        return HttpRequest.newBuilder(URI.create(url + "/storage/v1/object/" + bucket + "/" + path))
            .timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer " + key)
            .header("apikey", key);
    }

    public Upload upload(UUID memberId, UUID requestId, MultipartFile file) {
        if (file.getSize() > 5 * 1024 * 1024) throw new IllegalArgumentException(
            "El documento debe pesar como máximo 5 MB."
        );
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer el documento.");
        }
        String type = detect(bytes);
        String original = Optional.ofNullable(file.getOriginalFilename()).orElse("documento");
        String ext = type.equals("application/pdf")
            ? "pdf"
            : type.equals("image/png")
                ? "png"
                : "jpg";
        String lower = original.toLowerCase(Locale.ROOT);
        boolean extension =
            lower.endsWith("." + ext) || (ext.equals("jpg") && lower.endsWith(".jpeg"));
        if (!extension || !type.equals(file.getContentType())) throw new IllegalArgumentException(
            "El contenido, la extensión y el tipo del archivo deben coincidir: PDF, JPG o PNG."
        );
        String path = memberId + "/" + requestId + "/" + UUID.randomUUID() + "." + ext;
        try {
            HttpResponse<byte[]> response = client.send(
                request(path)
                    .header("Content-Type", type)
                    .header("x-upsert", "false")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                    .build(),
                HttpResponse.BodyHandlers.ofByteArray()
            );
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                deleteQuietly(path);
                throw new IllegalArgumentException(
                    "No se pudo cargar el documento. La solicitud no se envió. Intenta nuevamente."
                );
            }
        } catch (IOException e) {
            deleteQuietly(path);
            throw new IllegalArgumentException(
                "Falló la conexión con el almacenamiento. La solicitud no se envió."
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException(
                "La carga se interrumpió. La solicitud no se envió."
            );
        }
        return new Upload(path, "sustento." + ext, type, bytes.length);
    }

    static String detect(byte[] b) {
        if (
            b.length >= 5 && new String(b, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")
        ) return "application/pdf";
        if (
            b.length >= 8 &&
            Arrays.equals(
                Arrays.copyOf(b, 8),
                new byte[] { (byte) 137, 80, 78, 71, 13, 10, 26, 10 }
            )
        ) return "image/png";
        if (
            b.length >= 3 && b[0] == (byte) 255 && b[1] == (byte) 216 && b[2] == (byte) 255
        ) return "image/jpeg";
        throw new IllegalArgumentException("El archivo no tiene un formato PDF, JPG o PNG válido.");
    }

    public byte[] download(String path) {
        try {
            var response = client.send(
                request(path).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray()
            );
            if (response.statusCode() != 200) throw new IllegalArgumentException(
                "No se pudo recuperar el documento. Intenta nuevamente."
            );
            return response.body();
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo descargar el documento.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Descarga interrumpida.");
        }
    }

    public void deleteQuietly(String path) {
        try {
            var response = client.send(
                request(path).DELETE().build(),
                HttpResponse.BodyHandlers.discarding()
            );
            if (
                response.statusCode() >= 300 && response.statusCode() != 404
            ) LoggerFactory.getLogger(getClass()).warn(
                "Revisar objeto huérfano en Storage: {}",
                path
            );
        } catch (Exception e) {
            LoggerFactory.getLogger(getClass()).warn(
                "Revisar objeto huérfano en Storage: {}",
                path
            );
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
        }
    }
}
