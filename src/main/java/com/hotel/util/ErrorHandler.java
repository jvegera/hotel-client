package com.hotel.util;

import com.hotel.AppContext;
import com.hotel.auth.SessionExpiredException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import javafx.scene.control.Alert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Централизованный обработчик ошибок для асинхронных задач.
 * Превращает Throwable в UI-действие: диалог или навигацию.
 *
 * Вызывается ИЗ JAT (через Task.onFailed), поэтому Alert.showAndWait здесь безопасен.
 */
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    private ErrorHandler() {}

    public static void handle(Throwable t) {
        if (t == null) {
            log.warn("ErrorHandler called with null");
            return;
        }

        // Раскручиваем CompletionException и подобные обёртки
        Throwable cause = unwrap(t);

        if (cause instanceof SessionExpiredException) {
            handleSessionExpired();
            return;
        }

        if (cause instanceof StatusRuntimeException sre) {
            handleGrpc(sre);
            return;
        }

        log.error("Unexpected error", cause);
        showError("Что-то пошло не так",
                cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName());
    }

    private static void handleSessionExpired() {
        log.info("Session expired, returning to login");
        AppContext.get().sessionContext().clear();
        AppContext.get().router().showAuth();
        showInfo("Сессия истекла", "Пожалуйста, войдите снова.");
    }

    private static void handleGrpc(StatusRuntimeException e) {
        Status.Code code = e.getStatus().getCode();
        String description = e.getStatus().getDescription();
        log.warn("gRPC error: {} {}", code, description);

        switch (code) {
            case UNAVAILABLE -> showError("Нет соединения",
                    "Сервер недоступен. Проверьте подключение и попробуйте снова.");
            case DEADLINE_EXCEEDED -> showError("Таймаут",
                    "Сервер не отвечает. Попробуйте позже.");
            case PERMISSION_DENIED -> showError("Доступ запрещён",
                    description != null ? description : "У вас нет прав для этого действия.");
            case NOT_FOUND -> showWarning("Не найдено",
                    description != null ? description : "Запрошенный ресурс не найден.");
            case FAILED_PRECONDITION -> showWarning("Невозможно выполнить",
                    description != null ? description : "Действие невозможно в текущем состоянии.");
            case INVALID_ARGUMENT, ALREADY_EXISTS -> showWarning("Некорректные данные",
                    description != null ? description : "Проверьте введённые данные.");
            case UNAUTHENTICATED -> {
                // Сюда теоретически попадаем, только если AuthGuard не помог.
                // Считаем session expired.
                handleSessionExpired();
            }
            case INTERNAL, UNKNOWN -> showError("Ошибка сервера",
                    "Попробуйте позже. Если ошибка повторяется — обратитесь в поддержку.");
            default -> showError("Ошибка", code + ": " + (description != null ? description : ""));
        }
    }

    private static Throwable unwrap(Throwable t) {
        // Task иногда оборачивает в RuntimeException; снимаем один-два слоя
        Throwable cur = t;
        for (int i = 0; i < 3 && cur.getCause() != null; i++) {
            if (cur instanceof StatusRuntimeException || cur instanceof SessionExpiredException) {
                return cur;
            }
            cur = cur.getCause();
        }
        return cur;
    }

    public static void showError(String header, String content) {
        showAlert(Alert.AlertType.ERROR, header, content);
    }

    public static void showWarning(String header, String content) {
        showAlert(Alert.AlertType.WARNING, header, content);
    }

    public static void showInfo(String header, String content) {
        showAlert(Alert.AlertType.INFORMATION, header, content);
    }

    private static void showAlert(Alert.AlertType type, String header, String content) {
        Alert alert = new Alert(type);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }
}