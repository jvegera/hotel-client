package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.room.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class RoomTypeServiceClient {

    private final RoomTypeServiceGrpc.RoomTypeServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoomTypeServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoomTypeServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public RoomType getRoomType(long id) {
        return authGuard.call(() -> stub.getRoomType(
                GetRoomTypeRequest.newBuilder().setId(id).build()));
    }

    public List<RoomType> listRoomTypes() {
        return authGuard.call(() -> stub.listRoomTypes(
                ListRoomTypesRequest.newBuilder().build()).getRoomTypesList());
    }

    public RoomType createRoomType(CreateRoomTypeRequest request) {
        return authGuard.call(() -> stub.createRoomType(request));
    }

    public RoomType updateRoomType(UpdateRoomTypeRequest request) {
        return authGuard.call(() -> stub.updateRoomType(request));
    }

    public void deleteRoomType(long id) {
        authGuard.call(() -> stub.deleteRoomType(
                DeleteRoomTypeRequest.newBuilder().setId(id).build()));
    }
}
