package ma.clinic.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ma.clinic.notification.dto.AlertDtos.AlertDto;
import ma.clinic.notification.model.Alert;
import ma.clinic.notification.model.AlertSeverity;
import ma.clinic.notification.model.AlertType;
import org.junit.jupiter.api.Test;

class AlertReadStateTest {

    private Alert alert() {
        return new Alert(7L, AlertType.NO_MEASUREMENT, AlertSeverity.WARNING, "detail");
    }

    @Test
    void newAlertIsUnread() {
        Alert a = alert();
        assertFalse(a.isRead());
        AlertDto dto = AlertMapper.toDto(a, 0, true);
        assertNull(dto.readAt());
        assertNull(dto.readBy());
    }

    @Test
    void markReadKeepsTheFirstReader() {
        Alert a = alert();
        a.markRead("assistant1");
        a.markRead("doctor1");
        assertTrue(a.isRead());
        assertEquals("assistant1", a.getReadBy());
        assertNotNull(a.getReadAt());
        AlertDto dto = AlertMapper.toDto(a, 0, true);
        assertEquals("assistant1", dto.readBy());
    }

    @Test
    void markUnreadClearsTheMarker() {
        Alert a = alert();
        a.markRead("assistant1");
        a.markUnread();
        assertFalse(a.isRead());
        assertNull(a.getReadBy());
    }

    @Test
    void doctorStillNeverSeesTheDetailText() {
        Alert a = alert();
        a.markRead("doctor1");
        assertNull(AlertMapper.toDto(a, 0, false).detail());
    }
}
