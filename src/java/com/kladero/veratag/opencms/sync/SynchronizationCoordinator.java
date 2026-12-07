package com.kladero.veratag.opencms.sync;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

public final class SynchronizationCoordinator {
    private final ReentrantLock lock = new ReentrantLock(true);

    public <T> T exclusively(Supplier<T> operation) {
        lock.lock();
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }
}
