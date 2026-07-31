package com.hotel.gui;

import com.hotel.room.v1.Room;

/**
 * Параметр, передаваемый при навигации на страницу создания бронирования.
 */
public record BookingCreationParams(Room room) {
}
