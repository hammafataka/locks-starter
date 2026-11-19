package dev.mfataka.locks.api.exception;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 15.04.2025 8:53
 */
public class LockAcquisitionException extends LockOperationException {
    public LockAcquisitionException(final String lockName) {
        super(lockName);
    }

    public LockAcquisitionException(final String lockName, final String message, final Throwable cause) {
        super(lockName, message, cause);
    }

    public LockAcquisitionException(final String lockName, final String message) {
        super(lockName, message);
    }

    public LockAcquisitionException(final String lockName, final Throwable e) {
        super(lockName, e);
    }
}
