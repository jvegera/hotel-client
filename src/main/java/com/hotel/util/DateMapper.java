package com.hotel.util;

import com.google.type.Date;

import java.time.LocalDate;

/**
 * Двусторонняя конвертация между java.time.LocalDate и google.type.Date.
 */
public final class DateMapper {

    private DateMapper() {}

    public static Date toProto(LocalDate localDate) {
        if (localDate == null) {
            return Date.getDefaultInstance(); // year=0, month=0, day=0
        }
        return Date.newBuilder()
                .setYear(localDate.getYear())
                .setMonth(localDate.getMonthValue())
                .setDay(localDate.getDayOfMonth())
                .build();
    }

    public static LocalDate fromProto(Date date) {
        if (date == null
                || (date.getYear() == 0 && date.getMonth() == 0 && date.getDay() == 0)) {
            return null;
        }
        return LocalDate.of(date.getYear(), date.getMonth(), date.getDay());
    }
}