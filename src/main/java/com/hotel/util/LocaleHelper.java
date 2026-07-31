package com.hotel.util;

/**
 * Локализация серверных статусов/категорий для отображения в UI.
 */
public final class LocaleHelper {

    private LocaleHelper() {}

    public static String localizeBookingStatus(String status) {
        if (status == null) return "";
        return switch (status.toUpperCase()) {
            case "PENDING" -> "Ожидает";
            case "CONFIRMED" -> "Подтверждено";
            case "CANCELLED" -> "Отменено";
            case "COMPLETED" -> "Завершено";
            default -> status;
        };
    }

    public static String localizeRoomStatus(String status) {
        if (status == null) return "";
        return switch (status.toUpperCase()) {
            case "AVAILABLE" -> "Свободен";
            case "OCCUPIED" -> "Занят";
            case "MAINTENANCE" -> "Обслуживание";
            case "OUT_OF_ORDER" -> "Не работает";
            case "RESERVED" -> "Забронирован";
            case "CLEANING" -> "Уборка";
            default -> status;
        };
    }

    public static String localizeRole(String role) {
        if (role == null) return "";
        return switch (role.toUpperCase()) {
            case "ADMIN" -> "Администратор";
            case "USER" -> "Пользователь";
            default -> role;
        };
    }

    public static String localizeRoomCategory(String category) {
        if (category == null) return "";
        return switch (category.toUpperCase()) {
            case "STANDARD" -> "Стандарт";
            case "COMFORT" -> "Комфорт";
            case "SUPERIOR" -> "Улучшенный";
            case "DELUXE" -> "Делюкс";
            case "SUITE" -> "Люкс";
            case "JUNIOR_SUITE" -> "Полулюкс";
            case "FAMILY" -> "Семейный";
            case "ECONOMY" -> "Эконом";
            case "BUSINESS" -> "Бизнес";
            case "PRESIDENTIAL" -> "Президентский";
            default -> category;
        };
    }
}
