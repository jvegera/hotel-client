package com.hotel.auth;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Парсит JWT для извлечения claims:
 *  - exp (когда токен истечёт)
 *  - username (идентификация пользователя)
 *  - roles (для ролевой видимости в UI)
 *
 * Подпись НЕ проверяем — это ответственность сервера.
 */
public class JwtParser {

    private static final Logger log = LoggerFactory.getLogger(JwtParser.class);

    public ParsedJwt parse(String token) {
        try {
            DecodedJWT jwt = JWT.decode(token);

            Instant expiresAt = jwt.getExpiresAt() != null
                    ? jwt.getExpiresAt().toInstant()
                    : null;

            String username = extractUsername(jwt);
            long userId = extractUserId(jwt);
            List<String> roles = extractRoles(jwt);

            return new ParsedJwt(expiresAt, username, userId, roles);
        } catch (Exception e) {
            log.error("Failed to parse JWT", e);
            throw new IllegalArgumentException("Invalid JWT", e);
        }
    }

    private String extractUsername(DecodedJWT jwt) {
        Claim claim = jwt.getClaim("username");
        if (!claim.isNull() && !claim.isMissing()) {
            return claim.asString();
        }
        String subject = jwt.getSubject();
        return subject != null ? subject : "";
    }

    private long extractUserId(DecodedJWT jwt) {
        Claim claim = jwt.getClaim("user_id");
        if (!claim.isNull() && !claim.isMissing()) {
            return claim.asLong();
        }
        Claim sub = jwt.getClaim("sub");
        if (!sub.isNull() && !sub.isMissing()) {
            try {
                return Long.parseLong(sub.asString());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    private List<String> extractRoles(DecodedJWT jwt) {
        Claim claim = jwt.getClaim("roles");
        if (claim.isNull() || claim.isMissing()) {
            return Collections.emptyList();
        }
        try {
            List<String> roles = claim.asList(String.class);
            return roles != null ? roles : Collections.emptyList();
        } catch (Exception e) {
            log.warn("Could not parse 'roles' claim as list of strings", e);
            return Collections.emptyList();
        }
    }

    public record ParsedJwt(Instant expiresAt, String username, long userId, List<String> roles) {
    }
}
