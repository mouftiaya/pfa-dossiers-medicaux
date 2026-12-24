package ma.clinic.consultation.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Private file storage of the generated PDFs. Files live in a folder that is not served by any web path; the name on
 * disk is a random UUID, so a client can never choose a path. Only the database row (with its access rules) tells
 * who may download a file.
 */
@Component
public class DocumentStorage {

    private final Path root;

    public DocumentStorage(@Value("${documents.storage-dir:./data/documents}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    /** Writes the bytes and returns the storage key (relative path). */
    public String store(Long patientId, byte[] content) {
        String key = "patient-" + patientId + "/" + UUID.randomUUID() + ".pdf";
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "The document could not be stored");
        }
        return key;
    }

    public byte[] read(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The document file is missing");
        }
    }

    /** Best effort clean-up when a later step fails. */
    public void deleteQuietly(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException | RuntimeException ignored) {
            // nothing more to do
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document reference");
        }
        return path;
    }
}
