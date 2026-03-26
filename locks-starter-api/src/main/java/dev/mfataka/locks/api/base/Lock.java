package dev.mfataka.locks.api.base;

import java.time.Duration;
import java.util.Collection;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.enums.LockType;

/**
 * A factory and registry for creating, retrieving, and managing locks of a specific type.
 *
 * <p>{@code Lock} serves as the central access point for obtaining {@link Locker} instances
 * by name. Implementations maintain an internal registry (typically a {@code ConcurrentHashMap})
 * and create lockers on demand via {@link #get(String)}.
 *
 * <h3>Thread safety:</h3>
 * <p>All local implementations ({@code SimpleLock}, {@code SimpleJvmLock}, {@code ReactiveLock})
 * use {@code ConcurrentHashMap.computeIfAbsent} for atomic locker creation and
 * {@code ConcurrentHashMap.remove(key, value)} for atomic cleanup. These are annotated
 * {@code @ThreadSafe}.
 *
 * <h3>Available implementations:</h3>
 * <ul>
 *   <li>{@code SimpleLock} — local blocking locks (owner-thread release required)</li>
 *   <li>{@code SimpleJvmLock} — local blocking locks (any thread can release)</li>
 *   <li>{@code ReactiveLock} — local reactive locks</li>
 *   <li>{@code SimpleDistributedLock} — JDBC-backed distributed blocking locks</li>
 *   <li>{@code DefaultReactiveDistributedLock} — JDBC-backed distributed reactive locks</li>
 * </ul>
 *
 * <h3>Usage:</h3>
 * <pre>{@code
 * // Obtain a lock factory from the registry
 * Lock<SimpleLocker> factory = LockRegistry.simpleLock();
 *
 * // Get or create a locker by name
 * SimpleLocker locker = factory.get("my-critical-section");
 *
 * // Use the locker
 * locker.accept(() -> doCriticalWork()).get();
 *
 * // Cleanup expired locks (periodic housekeeping)
 * int cleaned = factory.clearAllLocks(Duration.ofMinutes(10));
 *
 * // Remove a specific locker
 * factory.remove("my-critical-section");
 * }</pre>
 *
 * @param <T> the type of {@link Locker} this factory produces
 * @author HAMMA FATAKA
 * @see Locker
 * @see LockContext
 */
public interface Lock<T extends Locker> {

    /**
     * Gets an existing locker by name or creates a new one if it doesn't exist.
     *
     * <p>This operation is atomic in local implementations — concurrent calls with the
     * same name return the same locker instance.
     *
     * @param lockName the unique name identifying the lock
     * @return the existing or newly created locker
     */
    T get(final String lockName);

    /**
     * Removes the locker with the specified name from the registry.
     *
     * <p>If the locker exists, it is removed and any associated handlers are cleaned up.
     * If the locker is currently held, it is still removed from the registry — the holding
     * thread's release call will silently succeed but the locker won't be reachable via
     * {@link #get(String)} anymore.
     *
     * @param lockName the name of the locker to remove
     * @return {@code true} if the locker was found and removed, {@code false} if it didn't exist
     */
    boolean remove(final String lockName);

    /**
     * Checks if a locker with the specified name exists in the registry.
     *
     * @param lockName the name to check
     * @return {@code true} if a locker with this name exists
     */
    boolean exists(final String lockName);

    /**
     * Removes all lockers that were last acquired more than {@code maxAge} ago.
     *
     * <p>This is intended for periodic housekeeping to clean up stale or abandoned locks.
     * Lockers that were never acquired ({@code lastLockedAt == 0}) are not considered expired.
     * Lockers are removed regardless of their current lock state — this is intentional for
     * crash recovery where locks may be stuck in a held state.
     *
     * <p>In local implementations, removal is atomic using {@code ConcurrentHashMap.remove(key, value)}
     * — a locker that was re-created by another thread between the check and the removal
     * will not be accidentally deleted.
     *
     * @param maxAge the maximum allowed age; lockers older than this are removed
     * @return the number of lockers removed
     */
    int clearAllLocks(final Duration maxAge);

    /**
     * Removes all lockers that are currently in a released (not held) state.
     *
     * <p>This is a memory hygiene operation — it cleans up idle lockers that are no longer
     * in use. Lockers that are currently held are not affected.
     *
     * @return the number of lockers removed
     */
    int clearAllLocks();

    /**
     * Returns the number of lockers currently in the registry.
     *
     * @return the count of registered lockers
     */
    int existingLocksCount();

    /**
     * Returns a snapshot of all lockers currently in the registry.
     *
     * <p>The returned collection is a copy — modifications to it do not affect the registry.
     *
     * @return an immutable collection of all registered lockers
     */
    Collection<Locker> getLockers();

    /**
     * Returns the lock type indicating whether this factory produces local or distributed locks.
     *
     * @return {@link LockType#LOCAL} or {@link LockType#DISTRIBUTED}
     */
    LockType getLockType();

    /**
     * Returns the lock mode indicating whether this factory produces blocking or reactive locks.
     *
     * @return {@link LockMode#BLOCKING} or {@link LockMode#REACTIVE}
     */
    LockMode getLockMode();

    /**
     * Returns the context metadata for this lock factory, including its name,
     * whether it is cleanable, and whether debug logging is enabled.
     *
     * @return the lock context for this factory
     */
    LockContext getLockContext();
}