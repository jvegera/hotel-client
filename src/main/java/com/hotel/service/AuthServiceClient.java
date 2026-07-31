package com.hotel.service;

import com.hotel.auth.JwtParser;
import com.hotel.auth.SessionContext;
import com.hotel.user.v1.*;
import io.grpc.ManagedChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Обёртка над AuthService gRPC stub.
 * НЕ оборачивается в AuthGuard — это сам auth-сервис, рекурсия не нужна.
 * После login/refresh обновляет SessionContext.
 */
public class AuthServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceClient.class);

    private final AuthServiceGrpc.AuthServiceBlockingStub stub;
    private final SessionContext sessionContext;
    private final JwtParser jwtParser;

    public AuthServiceClient(ManagedChannel channel,
                             SessionContext sessionContext,
                             JwtParser jwtParser) {
        this.stub = AuthServiceGrpc.newBlockingStub(channel);
        this.sessionContext = sessionContext;
        this.jwtParser = jwtParser;
    }

    public void login(String username, String password) {
        log.debug("Login: {}", username);
        TokenResponse resp = stub.login(LoginRequest.newBuilder()
                .setUsername(username)
                .setPassword(password)
                .build());
        applySession(resp);
    }

    public long register(String username, String password,
                         String firstName, String lastName) {
        log.debug("Register: {}", username);
        RegisterResponse resp = stub.register(RegisterRequest.newBuilder()
                .setUsername(username)
                .setPassword(password)
                .setFirstName(firstName)
                .setLastName(lastName)
                .build());
        return resp.getUserId();
    }

    /**
     * Используется AuthGuard'ом для refresh.
     */
    public void refresh() {
        String refreshToken = sessionContext.getRefreshToken();
        if (refreshToken == null) {
            throw new IllegalStateException("No refresh token available");
        }
        log.debug("Refreshing token");
        TokenResponse resp = stub.refresh(RefreshRequest.newBuilder()
                .setRefreshToken(refreshToken)
                .build());
        applySession(resp);
    }

    public void logout() {
        String refreshToken = sessionContext.getRefreshToken();
        if (refreshToken == null) return;
        log.debug("Logging out");
        try {
            stub.logout(LogoutRequest.newBuilder()
                    .setRefreshToken(refreshToken)
                    .build());
        } catch (Exception e) {
            log.warn("Logout failed (non-critical)", e);
        } finally {
            sessionContext.clear();
        }
    }

    private void applySession(TokenResponse resp) {
        JwtParser.ParsedJwt parsed = jwtParser.parse(resp.getAccessToken());
        sessionContext.setSession(
                resp.getAccessToken(),
                resp.getRefreshToken(),
                parsed.expiresAt(),
                parsed.username(),
                parsed.userId(),
                parsed.roles()
        );
    }
}
