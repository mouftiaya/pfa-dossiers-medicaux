package ma.clinic.consultation.controller;

import java.util.List;

import ma.clinic.consultation.client.AuditClient;
import ma.clinic.consultation.dto.DocumentDtos.DocumentDto;
import ma.clinic.consultation.model.MedicalDocument;
import ma.clinic.consultation.repository.MedicalDocumentRepository;
import ma.clinic.consultation.service.DocumentAccess;
import ma.clinic.consultation.service.DocumentStorage;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Stored PDF documents. Files live in a private directory (never a public URL); every read goes through here and the
 * access rule is checked on the server.
 */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final MedicalDocumentRepository documents;
    private final DocumentStorage storage;
    private final AuditClient audit;

    public DocumentController(MedicalDocumentRepository documents, DocumentStorage storage, AuditClient audit) {
        this.documents = documents;
        this.storage = storage;
        this.audit = audit;
    }

    /** Documents of a patient, as seen by the caller (doctor: all versions; assistant: validated and current). */
    @GetMapping
    public List<DocumentDto> ofPatient(@RequestParam Long patientId, Authentication authentication) {
        String role = role(authentication);
        if ("PATIENT".equals(role)) { // a patient only ever sees his own documents, whatever the parameter says
            return mine(authentication);
        }
        return documents.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .filter(d -> allowed(role, null, d))
                .map(DocumentDto::from).toList();
    }

    @GetMapping("/mine")
    public List<DocumentDto> mine(Authentication authentication) {
        Long patientId = patientId(authentication);
        if (patientId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No patient record is linked to this account");
        }
        return documents.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .filter(d -> allowed("PATIENT", patientId, d))
                .map(DocumentDto::from).toList();
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id, Authentication authentication) {
        MedicalDocument d = documents.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        if (!allowed(role(authentication), patientId(authentication), d)) {
            audit.record(authentication.getName(), "DOCUMENT_DOWNLOAD", "document:" + id, "DENIED", null);
            // 404 rather than 403 so a patient cannot probe for other people's document ids
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
        }
        byte[] content = storage.read(d.getStorageKey());
        audit.record(authentication.getName(), "DOCUMENT_DOWNLOAD", "document:" + id, "SUCCESS", null);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + d.getFileName() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(content);
    }

    private static boolean allowed(String role, Long callerPatientId, MedicalDocument d) {
        return DocumentAccess.canRead(role, callerPatientId, d.getPatientId(), d.getStatus(), d.getSupersededAt() == null);
    }

    private static String role(Authentication a) {
        return a.getAuthorities().stream().map(g -> g.getAuthority().replaceFirst("^ROLE_", "")).findFirst().orElse(null);
    }

    private static Long patientId(Authentication a) {
        if (a.getPrincipal() instanceof Jwt jwt) {
            Object claim = jwt.getClaim("patientId");
            if (claim instanceof Number n) {
                return n.longValue();
            }
            if (claim instanceof String s && s.matches("\\d+")) {
                return Long.valueOf(s);
            }
        }
        return null;
    }
}
