package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.booking.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class BookingStatusServiceClient {

    private final BookingStatusServiceGrpc.BookingStatusServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public BookingStatusServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = BookingStatusServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public BookingStatus getBookingStatus(long id) {
        return authGuard.call(() -> stub.getBookingStatus(
                GetBookingStatusRequest.newBuilder().setId(id).build()));
    }

    public List<BookingStatus> listBookingStatuses() {
        return authGuard.call(() -> stub.listBookingStatuses(
                ListBookingStatusesRequest.getDefaultInstance())
                .getStatusesList());
    }

    public BookingStatus createBookingStatus(String name) {
        return authGuard.call(() -> stub.createBookingStatus(
                CreateBookingStatusRequest.newBuilder().setName(name).build()));
    }

    public BookingStatus updateBookingStatus(long id, String name) {
        return authGuard.call(() -> stub.updateBookingStatus(
                UpdateBookingStatusRequest.newBuilder().setId(id).setName(name).build()));
    }

    public void deleteBookingStatus(long id) {
        authGuard.call(() -> stub.deleteBookingStatus(
                DeleteBookingStatusRequest.newBuilder().setId(id).build()));
    }
}
