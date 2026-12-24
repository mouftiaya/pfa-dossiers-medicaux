package ma.clinic.consultation.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import ma.clinic.consultation.model.ConsultationStatus;

/** Pure rules of the consultation life cycle (no Spring, easy to test). */
public final class ConsultationWorkflow {

    private static final Map<ConsultationStatus, Set<ConsultationStatus>> ALLOWED = Map.of(
            ConsultationStatus.SCHEDULED, EnumSet.of(ConsultationStatus.IN_PROGRESS, ConsultationStatus.CANCELLED),
            ConsultationStatus.IN_PROGRESS, EnumSet.of(ConsultationStatus.COMPLETED, ConsultationStatus.CANCELLED),
            ConsultationStatus.COMPLETED, EnumSet.noneOf(ConsultationStatus.class),
            ConsultationStatus.CANCELLED, EnumSet.noneOf(ConsultationStatus.class));

    private ConsultationWorkflow() {
    }

    public static boolean canTransition(ConsultationStatus from, ConsultationStatus to) {
        return from != null && to != null && ALLOWED.get(from).contains(to);
    }

    /** Status of a newly created consultation: COMPLETED when not given (an already-held visit, as before). */
    public static ConsultationStatus initialStatus(ConsultationStatus requested) {
        return requested == null ? ConsultationStatus.COMPLETED : requested;
    }

    public static boolean isAllowedAtCreation(ConsultationStatus status) {
        return status != ConsultationStatus.CANCELLED;
    }

    /** SCHEDULED visits are in the future (or today); other statuses cannot be in the future. Returns an error or null. */
    public static String validateDate(ConsultationStatus status, LocalDate date, LocalDate today) {
        if (date == null) {
            return "The consultation date is required";
        }
        if (status == ConsultationStatus.SCHEDULED) {
            return date.isBefore(today) ? "A scheduled consultation cannot be in the past" : null;
        }
        return date.isAfter(today) ? "The date of a consultation already held cannot be in the future" : null;
    }
}
