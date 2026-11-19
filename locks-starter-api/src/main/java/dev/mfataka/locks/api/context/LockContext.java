package dev.mfataka.locks.api.context;

import lombok.extern.slf4j.Slf4j;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 17.04.2025 11:19
 */
@Slf4j
public record LockContext(String factoryName, boolean isCleanable) {


    public static LockContext nonCleanable(final String name) {
        return new LockContext(name, false);
    }

    public static LockContext cleanable(final String name) {
        return new LockContext(name, true);
    }
}
