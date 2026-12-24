package ma.clinic.auth.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AuditLogTest {

    @Test
    void oldConstructorStillWorksAndLeavesResourceAndOutcomeEmpty() {
        AuditLog line = new AuditLog("admin", "USER_CREATED", "assistant1");
        assertNull(line.getResource());
        assertNull(line.getOutcome());
        assertNotNull(line.getCreatedAt());
    }

    @Test
    void recordsActorActionResourceOutcomeAndTime() {
        AuditLog line = new AuditLog("dr.alami", "RESULT_VALIDATE", "result:12", "SUCCESS", null);
        assertEquals("dr.alami", line.getUsername());
        assertEquals("RESULT_VALIDATE", line.getAction());
        assertEquals("result:12", line.getResource());
        assertEquals("SUCCESS", line.getOutcome());
        assertNotNull(line.getCreatedAt());
    }

    @Test
    void tooLongTextIsCutInsteadOfFailingTheBusinessOperation() {
        AuditLog line = new AuditLog("u", "A", "x".repeat(300), "FAILURE", "y".repeat(900));
        assertEquals(120, line.getResource().length());
        assertEquals(500, line.getDetails().length());
    }
}
