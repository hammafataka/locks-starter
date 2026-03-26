package dev.mfataka.locks.api.base;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.mfataka.locks.api.exception.LockAcquisitionException;

/**
 * @author HAMMA FATAKA
 */
@ExtendWith(MockitoExtension.class)
class MockedAutoHandlerTest {
    @Mock
    BaseLocker lock;

    @Test
    void of_nullLock_throwsNpe() {
        assertThrows(NullPointerException.class, () -> AutoHandler.of(null));
    }

    @Test
    void accept_nullRunnable_throwsNpe() {
        assertThrows(NullPointerException.class, () -> AutoHandler.of(lock).accept(null));
    }

    @Test
    void map_nullSupplier_throwsNpe() {
        assertThrows(NullPointerException.class, () -> AutoHandler.of(lock).map(null));
    }

    @Test
    void get_withoutTimeout_usesTryLock_and_releases_whenAcquired_runnableOnly() {
        when(lock.tryLock()).thenReturn(true);

        AtomicBoolean called = new AtomicBoolean(false);

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> called.set(true));

        assertNull(handler.get());
        assertTrue(called.get());

        final var inOrder = inOrder(lock);
        inOrder.verify(lock).tryLock();
        inOrder.verify(lock).releaseLock();
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void get_withoutTimeout_throwsLockAcquisitionException_whenNotAcquired() {
        when(lock.tryLock()).thenReturn(false);

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> fail("should not run"));

        assertThrows(LockAcquisitionException.class, handler::get);

        verify(lock).tryLock();
        verify(lock, never()).releaseLock();
    }

    @Test
    void getOrElse_withoutTimeout_returnsFallback_whenNotAcquired() {
        when(lock.tryLock()).thenReturn(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN");

        assertEquals("FALLBACK", handler.getOrElse(() -> "FALLBACK"));

        verify(lock).tryLock();
        verify(lock, never()).releaseLock();
        verifyNoMoreInteractions(lock);
    }

    @Test
    void get_withTimeout_usesObtainLock_and_releases_whenAcquired() throws Exception {
        Duration timeout = Duration.ofMillis(250);
        when(lock.obtainLock(timeout)).thenReturn(true);

        AtomicBoolean called = new AtomicBoolean(false);

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .accept(() -> called.set(true));

        assertNull(handler.get(timeout));
        assertTrue(called.get());

        final var inOrder = inOrder(lock);
        inOrder.verify(lock).obtainLock(timeout);
        inOrder.verify(lock).releaseLock();
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void get_withTimeout_nullTimeout_throwsNpe() {
        assertThrows(NullPointerException.class, () -> AutoHandler.of(lock).get(null));
    }

    @Test
    void obtainLockInterrupted_isPropagated_and_releaseNotCalled() throws Exception {
        Duration timeout = Duration.ofMillis(10);
        when(lock.obtainLock(timeout)).thenThrow(new InterruptedException("x"));

        InterruptedException ex = assertThrows(InterruptedException.class,
                () -> AutoHandler.of(lock).get(timeout));

        assertEquals("x", ex.getMessage());

        verify(lock).obtainLock(timeout);
        verify(lock, never()).releaseLock();
    }

    @Test
    void tryLockThrows_isHandled_by_onErrorReturn_and_doOnError_isCalled() {
        final var boom = new RuntimeException("tryLock failed");
        when(lock.tryLock()).thenThrow(boom);

        final var seen = new AtomicReference<Throwable>();

        final var v = AutoHandler.<String>of(lock)
                .doOnError(seen::set)
                .map(() -> "SHOULD_NOT_RUN")
                .onErrorReturn("FB")
                .get();

        assertEquals("FB", v);
        assertSame(boom, seen.get());
        verify(lock).tryLock();
        verify(lock, never()).releaseLock();
    }

    @Test
    void map_only_returnsMapperValue_and_releases_whenAcquired() {
        when(lock.tryLock()).thenReturn(true);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "OK");

        assertEquals("OK", handler.get());

        final var inOrder = inOrder(lock);
        inOrder.verify(lock).tryLock();
        inOrder.verify(lock).releaseLock();
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void acceptThenMap_changesType_fromVoidToString_and_runsBoth() {
        when(lock.tryLock()).thenReturn(true);

        StringBuilder order = new StringBuilder();

        AutoHandler<String> handler = AutoHandler.of(lock)
                .accept(() -> order.append("A"))
                .map(() -> {
                    order.append("B");
                    return "V";
                });

        assertEquals("V", handler.get());
        assertEquals("AB", order.toString());

        verify(lock).tryLock();
        verify(lock).releaseLock();
        verifyNoMoreInteractions(lock);
    }

    @Test
    void mapThenAccept_returnsVoid_and_preservesPriorMap_asSideEffect() {
        when(lock.tryLock()).thenReturn(true);

        StringBuilder order = new StringBuilder();

        AutoHandler<Void> handler = AutoHandler.of(lock)
                .map(() -> {
                    order.append("A");
                    return "IGNORED";
                })
                .accept(() -> order.append("B"));

        assertNull(handler.get());
        assertEquals("AB", order.toString());

        verify(lock).tryLock();
        verify(lock).releaseLock();
        verifyNoMoreInteractions(lock);
    }

    @Test
    void multipleMaps_thenAccept_runsAllMaps_asSideEffects_thenAcceptRunnable() {
        when(lock.tryLock()).thenReturn(true);

        StringBuilder order = new StringBuilder();

        AutoHandler<Void> handler = AutoHandler.of(lock)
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

        verify(lock).tryLock();
        verify(lock).releaseLock();
        verifyNoMoreInteractions(lock);
    }

    @Test
    void accept_preserves_prior_mapSideEffects_for_future_map() {
        when(lock.tryLock()).thenReturn(true);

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

        verify(lock).tryLock();
        verify(lock).releaseLock();
        verifyNoMoreInteractions(lock);
    }

    @Test
    void runnableThrows_doOnErrorRuns_and_then_onErrorReturn_applies_after_map() {
        when(lock.tryLock()).thenReturn(true);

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

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void runnableThrows_onErrorReturn_for_void_must_be_null() {
        when(lock.tryLock()).thenReturn(true);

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

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void mapperThrows_onErrorMap_mapsAndRethrows() {
        when(lock.tryLock()).thenReturn(true);

        IllegalStateException boom = new IllegalStateException("boom");
        IllegalArgumentException mapped = new IllegalArgumentException("mapped");

        AutoHandler<String> handler = AutoHandler.<String>of(lock)
                .<String>map(() -> {
                    throw boom;
                })
                .onErrorMap(t -> t instanceof IllegalStateException, t -> mapped);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, handler::get);
        assertSame(mapped, ex);

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void mapperThrows_onErrorReturn_returnsFallbackValue() {
        when(lock.tryLock()).thenReturn(true);

        AutoHandler<String> handler = AutoHandler.<String>of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void mapperThrows_noFallback_noMap_rethrowsRuntime() {
        when(lock.tryLock()).thenReturn(true);

        AutoHandler<String> handler = AutoHandler.of(lock).map(() -> {
            throw new RuntimeException("x");
        });

        assertThrows(RuntimeException.class, handler::get);

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void doOnError_predicateFilters_hookNotRun_whenPredicateFalse() {
        when(lock.tryLock()).thenReturn(true);

        AtomicBoolean ran = new AtomicBoolean(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .doOnError(t -> false, t -> ran.set(true))
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());
        assertFalse(ran.get());

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void doOnError_hookThrows_isIgnored_and_original_error_handling_applies() {
        when(lock.tryLock()).thenReturn(true);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new RuntimeException("x");
                })
                .doOnError(t -> {
                    throw new RuntimeException("hook");
                })
                .onErrorReturn("FB");

        assertEquals("FB", handler.get());

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void onErrorResume_predicateControls_fallback_usage() {
        when(lock.tryLock()).thenReturn(true);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .<String>map(() -> {
                    throw new IllegalStateException("x");
                })
                .onErrorResume(t -> t instanceof IllegalArgumentException, error -> "FB");

        assertThrows(IllegalStateException.class, handler::get);

        verify(lock).tryLock();
        verify(lock).releaseLock();
    }

    @Test
    void getOrElse_withTimeout_returnsFallback_whenNotAcquired() throws Exception {
        Duration timeout = Duration.ofMillis(250);
        when(lock.obtainLock(timeout)).thenReturn(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN");

        assertEquals("FALLBACK", handler.getOrElse(timeout, () -> "FALLBACK"));

        verify(lock).obtainLock(timeout);
        verify(lock, never()).releaseLock();
    }

    @Test
    void lockAcquisitionException_bypasses_errorHandlers() {
        when(lock.tryLock()).thenReturn(false);

        AtomicBoolean errorHandlerCalled = new AtomicBoolean(false);

        AutoHandler<String> handler = AutoHandler.of(lock)
                .map(() -> "SHOULD_NOT_RUN")
                .doOnError(t -> errorHandlerCalled.set(true))
                .onErrorReturn("FB");

        assertThrows(LockAcquisitionException.class, handler::get);
        assertFalse(errorHandlerCalled.get());

        verify(lock).tryLock();
        verify(lock, never()).releaseLock();
    }
}