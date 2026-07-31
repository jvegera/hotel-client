package com.hotel.auth;

/**
 * Бросается, когда refresh не удался и нужно заново логиниться.
 * Обрабатывается централизованно в ErrorHandler.
 */
public class SessionExpiredException extends RuntimeException {

    public SessionExpiredException() {
        super("Session expired");
    }

    public SessionExpiredException(String message) {
        super(message);
    }

    public SessionExpiredException(Throwable cause) {
        super("Session expired", cause);
    }
}