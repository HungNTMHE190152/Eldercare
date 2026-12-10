package com.eldercare.utils;

import com.eldercare.constants.Message;

import jakarta.servlet.http.Part;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

public final class AdmissionDocuments {
    public static final int MAX_MEGABYTES = 5;
    public static final int MAX_SIZE = MAX_MEGABYTES * 1024 * 1024;
    private final Path directory = Path.of(System.getenv().getOrDefault("ELDERCARE_ADMISSION_FILES",
            Path.of(System.getProperty("user.home"), ".eldercare", "admission").toString()));

    public String save(Part file, boolean required) throws IOException {
        if (file == null || file.getSize() == 0) {
            if (required) {
                throw new IllegalArgumentException(Message.PROOF_REQUIRED);
            }
            return null;
        }
        try (var input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_SIZE + 1);
            if (bytes.length > MAX_SIZE || bytes.length < 5
                    || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
                throw new IllegalArgumentException(Message.PDF_ONLY.formatted(MAX_MEGABYTES));
            }
            String key = UUID.randomUUID() + ".pdf";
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
    }

    public Path path(String key) {
        if (key == null || !key.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.pdf")) {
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
}
