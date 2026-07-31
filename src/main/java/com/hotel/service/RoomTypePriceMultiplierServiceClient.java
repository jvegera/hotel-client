package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.room.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class RoomTypePriceMultiplierServiceClient {

    private final RoomTypePriceMultiplierServiceGrpc.RoomTypePriceMultiplierServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoomTypePriceMultiplierServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoomTypePriceMultiplierServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public RoomTypePriceMultiplier setMultiplier(long roomTypeId, String date, String multiplier) {
        return authGuard.call(() -> stub.setMultiplier(
                SetMultiplierRequest.newBuilder()
                        .setRoomTypeId(roomTypeId)
                        .setDate(date)
                        .setMultiplier(multiplier)
                        .build()));
    }

    public List<RoomTypePriceMultiplier> listMultipliers(long roomTypeId, String dateFrom, String dateTo) {
        return authGuard.call(() -> stub.listMultipliers(
                ListMultipliersRequest.newBuilder()
                        .setRoomTypeId(roomTypeId)
                        .setDateFrom(dateFrom)
                        .setDateTo(dateTo)
                        .build())
                .getMultipliersList());
    }

    public void deleteMultiplier(long roomTypeId, String date) {
        authGuard.call(() -> stub.deleteMultiplier(
                DeleteMultiplierRequest.newBuilder()
                        .setRoomTypeId(roomTypeId)
                        .setDate(date)
                        .build()));
    }
}
