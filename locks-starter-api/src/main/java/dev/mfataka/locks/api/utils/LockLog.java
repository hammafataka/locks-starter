package dev.mfataka.locks.api.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 25.11.2022 13:41
 */
public final class LockLog {
    public static final String lockMessageLog = "locking with try lock, lockResult [{}]";
    public static final String asyncCancelReleaseLog = "mono triggered AsyncCancel, releasing lock, releaseResult [{}]";
    public static final String asyncDebugLog = "lock with name [{}] is releasing because of mono Async cancel trigger";
    public static final String errorDebugMessageLog = "lock with name [{}] releasing because of error occurrence, error message [{}]";
    public static final String errorInfoMessageLog = "error occurred releasing lock, releaseResult [{}]";
    public static final String releaseDebugMessageLog = "lock with name [{}] releasing normally, release result [{}]";
    public static final String releaseInfoMessageLog = "releasing lock normally, releaseResult [{}]";
    public static final String repeatDebugMessageLog = "repeating acquire lock, repeat context [{}]";
    public static final String durationDebugMessageLog = "locking lock [{}], with duration [{}]";
    public static final String graceFullLockMessage = "lock with name [{}], trying to lock gracefully";


    private final Logger log;
    private static volatile boolean debugEnabled;

    public static LockLog of(final Class<?> owner) {
        return new LockLog(owner);
    }

    private LockLog(final Class<?> owner) {
        this.log = LoggerFactory.getLogger(owner);
    }


    public static void init(boolean isDebugEnabled) {
        debugEnabled = isDebugEnabled;
        LoggerFactory.getLogger(LockLog.class).info("LockLog initialized, debugEnabled={}", debugEnabled);
    }

    public void trace(String message, Object... args) {
        log.trace(message, args);
    }

    public void info(String message, Object... args) {
        log.info(message, args);
    }

    public void debug(String message, Object... args) {
        log.debug(message, args);
    }

    public void warn(String message, Object... args) {
        log.warn(message, args);
    }

    public void error(String message, Object... args) {
        log.error(message, args);
    }


    public void debugIfEnabled(final String message, final Object... args) {
        if (debugEnabled) {
            log.debug(message, args);
        }
    }
}
