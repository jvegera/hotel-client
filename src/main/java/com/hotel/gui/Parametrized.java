package com.hotel.gui;

/**
 * Контроллер реализует этот интерфейс, если ему нужно принимать параметр
 * при навигации. Router после загрузки FXML вызовет onNavigatedTo(param).
 *
 * Пример: BookingCreationController implements Parametrized<BookingCreationParams>.
 */
public interface Parametrized<T> {
    void onNavigatedTo(T param);
}