package ma.clinic.patient.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import ma.clinic.patient.service.DuplicateRules.Person;
import ma.clinic.patient.service.DuplicateRules.Verdict;
import org.junit.jupiter.api.Test;

class DuplicateRulesTest {

    private static final LocalDate BIRTH = LocalDate.of(2003, 3, 15);

    private static Person p(Long id, String first, String last, LocalDate birth, String cin, String phone, String email) {
        return new Person(id, first, last, birth, cin, phone, email);
    }

    private static Verdict verdict(Person candidate, Person... existing) {
        return DuplicateRules.assess(candidate, List.of(existing)).verdict();
    }

    @Test
    void exactSamePatientTwiceIsBlocked() {
        Person old = p(1L, "Aya", "Moufti", BIRTH, null, "0612345678", "aya@mail.com");
        assertEquals(Verdict.BLOCK, verdict(p(null, "Aya", "Moufti", BIRTH, null, "06 12 34 56 78", "AYA@mail.com"), old));
        var a = DuplicateRules.assess(p(null, "aya", "MOUFTI", BIRTH, null, "+212612345678", null), List.of(old));
        assertEquals(Verdict.BLOCK, a.verdict());
        assertEquals(1L, a.matches().get(0).id()); // the existing record is identified
    }

    @Test
    void sameNameDifferentBirthDateIsAllowed() {
        Person old = p(1L, "Aya", "Moufti", BIRTH, null, "0612345678", null);
        assertEquals(Verdict.ALLOW, verdict(p(null, "Aya", "Moufti", LocalDate.of(1990, 1, 1), null, "0612345678", null), old));
    }

    @Test
    void sameCinIsAlwaysBlocked() {
        Person old = p(1L, "Aya", "Moufti", BIRTH, "ab 123456", null, null);
        assertEquals(Verdict.BLOCK, verdict(p(null, "Someone", "Else", LocalDate.of(1980, 2, 2), "AB123456", null, null), old));
    }

    @Test
    void sameNameAndBirthWithDifferentCinAreTwoPeople() {
        Person old = p(1L, "Aya", "Moufti", BIRTH, "AB123456", "0612345678", null);
        assertEquals(Verdict.ALLOW, verdict(p(null, "Aya", "Moufti", BIRTH, "CD654321", "0612345678", null), old));
    }

    @Test
    void sameNameAndBirthWithDifferentContactIsOnlyAWarning() {
        Person old = p(1L, "Aya", "Moufti", BIRTH, null, "0612345678", "a@mail.com");
        assertEquals(Verdict.WARN, verdict(p(null, "Aya", "Moufti", BIRTH, null, "0699999999", "b@mail.com"), old));
        // nothing to compare either: cannot confirm -> warning, not a block
        assertEquals(Verdict.WARN, verdict(p(null, "Aya", "Moufti", BIRTH, null, null, null),
                p(1L, "Aya", "Moufti", BIRTH, null, null, null)));
    }

    @Test
    void accentsCaseAndHyphensAreIgnoredButNamesAloneNeverBlockAnything() {
        assertEquals("helene marie", DuplicateRules.normalizeName("  Hélène-MARIE "));
        Person old = p(1L, "Hélène", "Tazi", BIRTH, null, "0612345678", null);
        assertEquals(Verdict.BLOCK, verdict(p(null, "helene", "TAZI", BIRTH, null, "0612345678", null), old));
        assertEquals(Verdict.ALLOW, verdict(p(null, "Hélène", "Tazi", LocalDate.of(2001, 1, 1), null, "0612345678", null), old));
    }

    @Test
    void blankCinIsTreatedAsNoCin() {
        assertNull(DuplicateRules.normalizeCin("  "));
        assertNull(DuplicateRules.normalizeCin(null));
        assertEquals("AB123456", DuplicateRules.normalizeCin(" ab-123 456 "));
        Person old = p(1L, "A", "B", BIRTH, "", null, null);
        assertEquals(Verdict.ALLOW, verdict(p(null, "C", "D", BIRTH, "", null, null), old)); // two empty CINs never collide
    }

    @Test
    void thePatientItselfIsIgnoredOnUpdate() {
        Person me = p(7L, "Aya", "Moufti", BIRTH, "AB123456", "0612345678", null);
        assertEquals(Verdict.ALLOW, verdict(p(7L, "Aya", "Moufti", BIRTH, "AB123456", "0612345678", null), me));
    }

    /** Check-then-insert on a shared list: with the keyed lock exactly one of 16 simultaneous identical registrations wins. */
    @Test
    void concurrentIdenticalRegistrationsCannotBypassTheCheck() throws Exception {
        List<Person> db = Collections.synchronizedList(new ArrayList<>());
        KeyedLocks locks = new KeyedLocks(64);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        int n = 16;
        CountDownLatch start = new CountDownLatch(1);
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            threads[i] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                Person candidate = p(null, "Aya", "Moufti", BIRTH, null, "0612345678", null);
                locks.run("aya|moufti|" + BIRTH, () -> {
                    boolean duplicate = DuplicateRules.assess(candidate, new ArrayList<>(db)).verdict() != Verdict.ALLOW;
                    if (duplicate) {
                        refused.incrementAndGet();
                    } else {
                        try {
                            Thread.sleep(5); // widen the race window
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        db.add(p((long) db.size() + 1, "Aya", "Moufti", BIRTH, null, "0612345678", null));
                        accepted.incrementAndGet();
                    }
                    return null;
                });
            });
            threads[i].start();
        }
        start.countDown();
        for (Thread t : threads) {
            t.join();
        }
        assertEquals(1, accepted.get());
        assertEquals(n - 1, refused.get());
        assertEquals(1, db.size());
        assertTrue(refused.get() > 0);
    }
}
