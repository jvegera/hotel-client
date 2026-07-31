package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.booking.v1.*;
import io.grpc.ManagedChannel;

public class BookingServiceClient {

    private final BookingServiceGrpc.BookingServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public BookingServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = BookingServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public BookingResponse getBooking(long id) {
        return authGuard.call(() -> stub.getBooking(
                GetBookingRequest.newBuilder().setId(id).build()));
    }

    public ListBookingsResponse listBookings(ListBookingsRequest request) {
        return authGuard.call(() -> stub.listBookings(request));
    }

    public BookingResponse createBooking(CreateBookingRequest request) {
        return authGuard.call(() -> stub.createBooking(request));
    }

    public BookingResponse confirmBooking(long id) {
        return authGuard.call(() -> stub.confirmBooking(
                ConfirmBookingRequest.newBuilder().setId(id).build()));
    }

    public BookingResponse cancelBooking(long id) {
        return authGuard.call(() -> stub.cancelBooking(
                CancelBookingRequest.newBuilder().setId(id).build()));
    }

    public BookingResponse completeBooking(long id) {
        return authGuard.call(() -> stub.completeBooking(
                CompleteBookingRequest.newBuilder().setId(id).build()));
    }

    public void deleteBooking(long id) {
        authGuard.call(() -> stub.deleteBooking(
                DeleteBookingRequest.newBuilder().setId(id).build()));
    }
}
