package dev.mfataka.locks.core.base;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.mfataka.locks.api.base.AutoHandler;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.exception.LockAcquisitionException;
import dev.mfataka.locks.core.locker.simple.SimpleLock;
import dev.mfataka.locks.core.locker.simple.SimpleLocker;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 02.02.2026 14:38
 */
public class AutoHandlerTest {

    private final LockContext context = LockContext.nonCleanable("test-factory");

    @Test
    void of_nullLock_throwsNpe() {
        assertThrows(NullPointerException.class, () -> AutoHandler.of(null));
    }

    @Test
    void accept_nullRunnable_throwsNpe() {
        assertThrows(NullPointerException.class, () -> getLock("handler-lock").accept(null));
    }

    @Test
    void map_nullSupplier_throwsNpe() {
        assertThrows(NullPointerException.class, () -> getLock("handler-lock").map(null));
    }

    @Test
    void get_withoutTimeout_usesTryLock_and_releases_whenAcquired_runnableOnly() {
        final var lock = getLock("handler-lock-1");
        AtomicBoolean called = new AtomicBoolean(false);

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> called.set(true));

        assertNull(handler.get());
        assertTrue(called.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void get_withoutTimeout_throwsLockAlreadyAcquiredException_whenNotAcquired() throws Exception {
        final var lock = getLock("handler-lock-2");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch testDone = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.tryLock();
            acquired.countDown();
            try {
                testDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            } finally {
                lock.releaseLock();
            }
        });
        holder.start();
        assertTrue(acquired.await(2, TimeUnit.SECONDS));

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> fail("should not run"));

        assertThrows(LockAcquisitionException.class, handler::get);

        testDone.countDown();
        holder.join(2000);
    }

    @Test
    void getOrElse_returnsFallback_whenNotAcquired() throws Exception {
        final var lock = getLock("handler-lock-3");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch testDone = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.tryLock();
            acquired.countDown();
            try {
                testDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            } finally {
                lock.releaseLock();
            }
        });
        holder.start();
        assertTrue(acquired.await(2, TimeUnit.SECONDS));

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN");

        assertEquals("FALLBACK", handler.getOrElse(() -> "FALLBACK"));

        testDone.countDown();
        holder.join(2000);
    }

    @Test
    void getOrElse_withTimeout_returnsFallback_whenNotAcquired() throws Exception {
        final var lock = getLock("handler-lock-4");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch testDone = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.tryLock();
            acquired.countDown();
            try {
                testDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            } finally {
                lock.releaseLock();
            }
        });
        holder.start();
        assertTrue(acquired.await(2, TimeUnit.SECONDS));

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN");

        assertEquals("FALLBACK", handler.getOrElse(Duration.ofMillis(100), () -> "FALLBACK"));

        testDone.countDown();
        holder.join(2000);
    }

    @Test
    void get_withTimeout_usesObtainLock_and_releases_whenAcquired() throws Exception {
        Duration timeout = Duration.ofMillis(250);
        final var lock = getLock("handler-lock-5");

        AtomicBoolean called = new AtomicBoolean(false);

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> called.set(true));

        assertNull(handler.get(timeout));
        assertTrue(called.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void get_withTimeout_nullTimeout_throwsNpe() {
        assertThrows(NullPointerException.class,
                () -> AutoHandler.of(getLock("handler-lock-6")).get((Duration) null));
    }

    @Test
    void map_only_returnsMapperValue_and_releases_whenAcquired() {
        final var lock = getLock("handler-lock-7");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "OK");

        assertEquals("OK", handler.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void acceptThenMap_changesType_fromVoidToString_and_runsBoth() {
        final var lock = getLock("handler-lock-8");

        StringBuilder order = new StringBuilder();

        AutoHandler<String> handler = AutoHandler.of(lock)
                .accept(() -> order.append("A"))
                .map(() -> {
                    order.append("B");
                    return "V";
                });

        assertEquals("V", handler.get());
        assertEquals("AB", order.toString());
        assertTrue(lock.isReleased());
    }

    @Test
    void mapThenAccept_returnsVoid_and_preservesPriorMap_asSideEffect() {
        final var lock = getLock("handler-lock-9");

        StringBuilder order = new StringBuilder();

        AutoHandler<Void> handler = AutoHandler.<String>of(lock)
                .map(() -> {
                    order.append("A");
                    return "IGNORED";
                })
                .accept(() -> order.append("B"));

        assertNull(handler.get());
        assertEquals("AB", order.toString());
        assertTrue(lock.isReleased());
    }

    @Test
    void multipleMaps_thenAccept_runsAllMaps_asSideEffects_thenAcceptRunnable() {
        final var lock = getLock("handler-lock-10");

        StringBuilder order = new StringBuilder();

        AutoHandler<Void> handler = AutoHandler.<String>of(lock)
                .map(() -> {
                    order.append("A");
                    return "1";
                })
                .map(() -> {
                    order.append("B");
                    return 2;
                })
                .accept(() -> order.append("C"));

        assertNull(handler.get());
        assertEquals("ABC", order.toString());
        assertTrue(lock.isReleased());
    }

    @Test
    void accept_preserves_prior_mapSideEffects_for_future_map() {
        final var lock = getLock("handler-lock-11");

        StringBuilder order = new StringBuilder();

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> {
                    order.append("A");
                    return "x";
                })
                .accept(() -> order.append("B"))
                .map(() -> {
                    order.append("C");
                    return "V";
                });

        assertEquals("V", handler.get());
        assertEquals("ABC", order.toString());
        assertTrue(lock.isReleased());
    }

    @Test
    void runnableThrows_doOnErrorRuns_and_then_onErrorReturn_applies_after_map() {
        final var lock = getLock("handler-lock-12");

        RuntimeException boom = new RuntimeException("boom");
        AtomicReference<Throwable> seen = new AtomicReference<>();

        AutoHandler<String> handler = AutoHandler.of(lock)
                .accept(() -> {
                    throw boom;
                })
                .doOnError(seen::set)
                .map(() -> "SHOULD_NOT_RUN")
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());
        assertSame(boom, seen.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void runnableThrows_onErrorReturn_for_void_must_be_null() {
        final var lock = getLock("handler-lock-13");

        RuntimeException boom = new RuntimeException("boom");
        AtomicReference<Throwable> seen = new AtomicReference<>();

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> {
                    throw boom;
                })
                .doOnError(seen::set)
                .onErrorReturn(null);

        assertNull(handler.get());
        assertSame(boom, seen.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void mapperThrows_onErrorMap_mapsAndRethrows() {
        final var lock = getLock("handler-lock-14");

        IllegalStateException boom = new IllegalStateException("boom");
        IllegalArgumentException mapped = new IllegalArgumentException("mapped");

        AutoHandler<String> handler = AutoHandler.<String>of(lock)
                .<String>map(() -> {
                    throw boom;
                })
                .onErrorMap(t -> t instanceof IllegalStateException, t -> mapped);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, handler::get);
        assertSame(mapped, ex);
        assertTrue(lock.isReleased());
    }

    @Test
    void mapperThrows_onErrorReturn_returnsFallbackValue() {
        final var lock = getLock("handler-lock-15");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void mapperThrows_noFallback_noMap_rethrowsRuntime() {
        final var lock = getLock("handler-lock-16");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> {
                    throw new RuntimeException("x");
                });

        assertThrows(RuntimeException.class, handler::get);
        assertTrue(lock.isReleased());
    }

    @Test
    void doOnError_predicateFilters_hookNotRun_whenPredicateFalse() {
        final var lock = getLock("handler-lock-17");

        AtomicBoolean ran = new AtomicBoolean(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .doOnError(t -> false, t -> ran.set(true))
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());
        assertFalse(ran.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void doOnError_hookThrows_isIgnored_and_original_error_handling_applies() {
        final var lock = getLock("handler-lock-18");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .doOnError(t -> {
                    throw new RuntimeException("hook");
                })
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());
        assertTrue(lock.isReleased());
    }

    @Test
    void onErrorResume_predicateControls_fallback_usage() {
        final var lock = getLock("handler-lock-19");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new IllegalStateException("x");
                })
                .onErrorResume(t -> t instanceof IllegalArgumentException, error -> "FB");

        assertThrows(IllegalStateException.class, handler::get);
        assertTrue(lock.isReleased());
    }

    @Test
    void LockAlreadyAcquiredException_bypasses_errorHandlers() throws Exception {
        final var lock = getLock("handler-lock-20");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch testDone = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.tryLock();
            acquired.countDown();
            try {
                testDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            } finally {
                lock.releaseLock();
            }
        });
        holder.start();
        assertTrue(acquired.await(2, TimeUnit.SECONDS));

        AtomicBoolean errorHandlerCalled = new AtomicBoolean(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN")
                .doOnError(t -> errorHandlerCalled.set(true))
                .onErrorReturn("FB");

        assertThrows(LockAcquisitionException.class, handler::get);
        assertFalse(errorHandlerCalled.get());

        testDone.countDown();
        holder.join(2000);
    }

    @Test
    void criticalSection_neverExecutes_whenLockNotAcquired() throws Exception {
        final var lock = getLock("handler-lock-21");
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch testDone = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.tryLock();
            acquired.countDown();
            try {
                testDone.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            } finally {
                lock.releaseLock();
            }
        });
        holder.start();
        assertTrue(acquired.await(2, TimeUnit.SECONDS));

        AtomicBoolean runnableCalled = new AtomicBoolean(false);
        AtomicBoolean supplierCalled = new AtomicBoolean(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .accept(() -> runnableCalled.set(true))
                .map(() -> {
                    supplierCalled.set(true);
                    return "SHOULD_NOT_RUN";
                });

        assertThrows(LockAcquisitionException.class, handler::get);
        assertFalse(runnableCalled.get());
        assertFalse(supplierCalled.get());

        testDone.countDown();
        holder.join(2000);
    }

    @Test
    void getOrElse_criticalSection_runs_whenAcquired() {
        final var lock = getLock("handler-lock-22");

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SUCCESS");

        assertEquals("SUCCESS", handler.getOrElse(() -> "FALLBACK"));
        assertTrue(lock.isReleased());
    }

    private SimpleLocker getLock(String lockName) {
        return SimpleLock.create(context).get(lockName);
    }
}