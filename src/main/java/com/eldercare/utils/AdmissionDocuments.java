package com.eldercare.utils;

import com.eldercare.constants.Message;

import jakarta.servlet.http.Part;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

public final class AdmissionDocuments {
    public static final int MAX_MEGABYTES = 5;
    public static final int MAX_SIZE = MAX_MEGABYTES * 1024 * 1024;
    private static final String KEY_PATTERN = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(?:pdf|png|jpg|jpeg|webp)";
    private final Path directory = Path.of(System.getenv().getOrDefault("ELDERCARE_ADMISSION_FILES",
            Path.of(System.getProperty("user.home"), ".eldercare", "admission").toString()));

    public String save(Part file, boolean required) throws IOException {
        return save(file, required, Message.PROOF_REQUIRED);
    }

    public String save(Part file, boolean required, String missingMessage) throws IOException {
        if (file == null || file.getSize() == 0) {
            if (required) {
                throw new IllegalArgumentException(missingMessage);
            }
            return null;
        }
        try (var input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_SIZE + 1);
            if (bytes.length > MAX_SIZE) {
                throw new IllegalArgumentException(Message.PDF_ONLY.formatted(MAX_MEGABYTES));
            }
            String extension = detectExtension(bytes);
            if (extension == null) {
                throw new IllegalArgumentException(Message.PDF_ONLY.formatted(MAX_MEGABYTES));
            }
            return writeNewFile(bytes, extension);
        }
    }

    /** Creates an independent copy of an already stored document key. */
    public String saveCopy(String sourceKey) throws IOException {
        Path source = path(sourceKey);
        if (source == null || !Files.isRegularFile(source)) {
            return null;
        }
        String ext = extensionOf(sourceKey);
        if (ext == null) {
            return null;
        }
        return writeNewFile(Files.readAllBytes(source), ext);
    }

    private String writeNewFile(byte[] bytes, String extension) throws IOException {
        String key = UUID.randomUUID() + extension;
        Files.createDirectories(directory);
        boolean created = false;
        try (var output = Files.newOutputStream(path(key), StandardOpenOption.CREATE_NEW)) {
            created = true;
            output.write(bytes);
        } catch (IOException exception) {
            if (created) {
                try {
                    discard(key);
                } catch (IOException cleanupError) {
                    exception.addSuppressed(cleanupError);
                }
            }
            throw exception;
        }
        return key;
    }

    public Path path(String key) {
        if (key == null || !key.matches(KEY_PATTERN)) {
            return null;
        }
        return directory.resolve(key);
    }

    public void discard(String key) throws IOException {
        var file = path(key);
        if (file != null) {
            Files.deleteIfExists(file);
        }
    }

    public static String detectExtension(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        if (bytes.length >= 5 && "%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.US_ASCII))) {
            return ".pdf";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return ".png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (bytes.length >= 12
                && "RIFF".equals(new String(bytes, 0, 4, StandardCharsets.US_ASCII))
                && "WEBP".equals(new String(bytes, 8, 4, StandardCharsets.US_ASCII))) {
            return ".webp";
        }
        return null;
    }

    public static String extensionOf(String key) {
        if (key == null) {
            return null;
        }
        int dot = key.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        String ext = key.substring(dot).toLowerCase(Locale.ROOT);
        return switch (ext) {
            case ".pdf", ".png", ".jpg", ".jpeg", ".webp" -> ext;
            default -> null;
        };
    }

    public static String contentType(String key) {
        String ext = extensionOf(key);
        if (ext == null) {
            return "application/octet-stream";
        }
        return switch (ext) {
            case ".pdf" -> "application/pdf";
            case ".png" -> "image/png";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".webp" -> "image/webp";
            default -> "application/octet-stream";
        };
    }

    public static boolean isImage(String key) {
        String ext = extensionOf(key);
        return ext != null && !".pdf".equals(ext);
    }
}
