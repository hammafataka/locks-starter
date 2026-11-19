package dev.mfataka.locks.core.utils;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import lombok.experimental.UtilityClass;

import dev.mfataka.locks.api.Locker;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 24.03.2026 19:24
 */
@UtilityClass
public class LockerUtils {

    public static <L extends Locker> int clearLocksAtomic(final ConcurrentHashMap<String, L> locks, final Predicate<L> condition) {
        int count = 0;
        for (final var entry : locks.entrySet()) {
            if (condition.test(entry.getValue())) {
                if (locks.remove(entry.getKey(), entry.getValue())) {
                    count++;
                }
            }
        }
        return count;
    }

    public long currentUnixTimeSeconds() {
        return System.currentTimeMillis() / 1000L;
    }
}
