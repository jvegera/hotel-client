package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.room.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class RoomStatusServiceClient {

    private final RoomStatusServiceGrpc.RoomStatusServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoomStatusServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoomStatusServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public RoomStatus getRoomStatus(long id) {
        return authGuard.call(() -> stub.getRoomStatus(
                GetRoomStatusRequest.newBuilder().setId(id).build()));
    }

    public List<RoomStatus> listRoomStatuses() {
        return authGuard.call(() -> stub.listRoomStatuses(
                ListRoomStatusesRequest.newBuilder().build()).getStatusesList());
    }

    public RoomStatus createRoomStatus(CreateRoomStatusRequest request) {
        return authGuard.call(() -> stub.createRoomStatus(request));
    }

    public RoomStatus updateRoomStatus(UpdateRoomStatusRequest request) {
        return authGuard.call(() -> stub.updateRoomStatus(request));
    }

    public void deleteRoomStatus(long id) {
        authGuard.call(() -> stub.deleteRoomStatus(
                DeleteRoomStatusRequest.newBuilder().setId(id).build()));
    }
}
