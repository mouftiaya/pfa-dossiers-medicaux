package ma.clinic.consultation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationStatus;
import org.junit.jupiter.api.Test;

class ConsultationWorkflowTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Test
    void scheduledCanStartOrBeCancelled() {
        assertTrue(ConsultationWorkflow.canTransition(ConsultationStatus.SCHEDULED, ConsultationStatus.IN_PROGRESS));
        assertTrue(ConsultationWorkflow.canTransition(ConsultationStatus.SCHEDULED, ConsultationStatus.CANCELLED));
        assertFalse(ConsultationWorkflow.canTransition(ConsultationStatus.SCHEDULED, ConsultationStatus.COMPLETED));
    }

    @Test
    void inProgressCanBeCompletedOrCancelled() {
        assertTrue(ConsultationWorkflow.canTransition(ConsultationStatus.IN_PROGRESS, ConsultationStatus.COMPLETED));
        assertTrue(ConsultationWorkflow.canTransition(ConsultationStatus.IN_PROGRESS, ConsultationStatus.CANCELLED));
        assertFalse(ConsultationWorkflow.canTransition(ConsultationStatus.IN_PROGRESS, ConsultationStatus.SCHEDULED));
    }

    @Test
    void completedAndCancelledAreFinal() {
        for (ConsultationStatus to : ConsultationStatus.values()) {
            assertFalse(ConsultationWorkflow.canTransition(ConsultationStatus.COMPLETED, to));
            assertFalse(ConsultationWorkflow.canTransition(ConsultationStatus.CANCELLED, to));
        }
    }

    @Test
    void nullStatusIsNeverATransition() {
        assertFalse(ConsultationWorkflow.canTransition(null, ConsultationStatus.COMPLETED));
        assertFalse(ConsultationWorkflow.canTransition(ConsultationStatus.SCHEDULED, null));
    }

    @Test
    void initialStatusDefaultsToCompletedLikeBefore() {
        assertEquals(ConsultationStatus.COMPLETED, ConsultationWorkflow.initialStatus(null));
        assertEquals(ConsultationStatus.SCHEDULED, ConsultationWorkflow.initialStatus(ConsultationStatus.SCHEDULED));
    }

    @Test
    void cannotCreateACancelledConsultation() {
        assertFalse(ConsultationWorkflow.isAllowedAtCreation(ConsultationStatus.CANCELLED));
        assertTrue(ConsultationWorkflow.isAllowedAtCreation(ConsultationStatus.SCHEDULED));
    }

    @Test
    void scheduledDateMustNotBeInThePast() {
        assertNull(ConsultationWorkflow.validateDate(ConsultationStatus.SCHEDULED, TODAY, TODAY));
        assertNull(ConsultationWorkflow.validateDate(ConsultationStatus.SCHEDULED, TODAY.plusDays(10), TODAY));
        assertNotNull(ConsultationWorkflow.validateDate(ConsultationStatus.SCHEDULED, TODAY.minusDays(1), TODAY));
    }

    @Test
    void heldConsultationCannotBeInTheFuture() {
        assertNull(ConsultationWorkflow.validateDate(ConsultationStatus.COMPLETED, TODAY, TODAY));
        assertNull(ConsultationWorkflow.validateDate(ConsultationStatus.COMPLETED, TODAY.minusDays(40), TODAY));
        assertNotNull(ConsultationWorkflow.validateDate(ConsultationStatus.COMPLETED, TODAY.plusDays(1), TODAY));
        assertNotNull(ConsultationWorkflow.validateDate(ConsultationStatus.IN_PROGRESS, TODAY.plusDays(1), TODAY));
    }

    @Test
    void missingDateIsRejected() {
        assertNotNull(ConsultationWorkflow.validateDate(ConsultationStatus.COMPLETED, null, TODAY));
    }

    @Test
    void legacyRowWithoutStatusReadsAsCompleted() {
        Consultation legacy = new Consultation(); // status column empty, as for rows created before version 8
        assertEquals(ConsultationStatus.COMPLETED, legacy.getStatus());
    }
}
