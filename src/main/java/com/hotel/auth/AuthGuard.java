package com.hotel.auth;

import com.hotel.service.AuthServiceClient;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Оборачивает RPC-вызовы:
 *  1) проактивный refresh (если access токен скоро истечёт)
 *  2) реактивный retry на UNAUTHENTICATED
 *  3) дедупликация параллельных refresh'ей
 *
 * Если refresh не удался — бросает SessionExpiredException.
 */
public class AuthGuard {

    private static final Logger log = LoggerFactory.getLogger(AuthGuard.class);

    /** За сколько секунд до истечения начинаем проактивный refresh. */
    private static final long REFRESH_THRESHOLD_SECONDS = 30;

    private final SessionContext sessionContext;
    private final AuthServiceClient authServiceClient;

    private final Object refreshLock = new Object();
    private volatile CompletableFuture<Void> ongoingRefresh;

    public AuthGuard(SessionContext sessionContext, AuthServiceClient authServiceClient) {
        this.sessionContext = sessionContext;
        this.authServiceClient = authServiceClient;
    }

    /**
     * Запустить RPC, при необходимости рефрешнув токен.
     */
    public <T> T call(Supplier<T> rpcCall) {
        // Если пользователь не залогинен — никаких guard'ов не делаем,
        // вызываем как есть (для публичных эндпоинтов, если будут).
        if (!sessionContext.isAuthenticated()) {
            return rpcCall.get();
        }

        // Проактивный refresh
        if (isAccessTokenExpiringSoon()) {
            log.debug("Proactive refresh");
            forceRefresh();
        }

        try {
            return rpcCall.get();
        } catch (StatusRuntimeException e) {
            // Реактивный retry
            if (e.getStatus().getCode() == Status.Code.UNAUTHENTICATED) {
                log.debug("Got UNAUTHENTICATED, trying refresh + retry");
                forceRefresh();
                return rpcCall.get(); // одна повторная попытка
            }
            throw e;
        }
    }

    private boolean isAccessTokenExpiringSoon() {
        Instant exp = sessionContext.getExpiresAt();
        if (exp == null) return false;
        return Instant.now().isAfter(exp.minusSeconds(REFRESH_THRESHOLD_SECONDS));
    }

    /**
     * Вызвать refresh. Если refresh уже идёт — ждать его, не запускать второй.
     */
    private void forceRefresh() {
        CompletableFuture<Void> current;
        synchronized (refreshLock) {
            if (ongoingRefresh == null || ongoingRefresh.isDone()) {
                ongoingRefresh = CompletableFuture.runAsync(this::doRefresh);
            }
            current = ongoingRefresh;
        }
        try {
            current.join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new SessionExpiredException(cause);
        }
    }

    private void doRefresh() {
        try {
            authServiceClient.refresh();
            log.debug("Refresh successful");
        } catch (Exception e) {
            log.warn("Refresh failed", e);
            sessionContext.clear();
            throw new SessionExpiredException(e);
        }
    }
}