package ma.clinic.patient.service;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Striped locks: two registrations with the same identity key never run their "check then insert" at the same
 * time inside this service instance. The database unique index on the CIN remains the guarantee across instances.
 */
public final class KeyedLocks {

    private final ReentrantLock[] locks;

    public KeyedLocks(int stripes) {
        locks = new ReentrantLock[stripes];
        for (int i = 0; i < stripes; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    public <T> T run(String key, Supplier<T> action) {
        ReentrantLock lock = locks[Math.floorMod(key.hashCode(), locks.length)];
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
