package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.room.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class RoomServiceClient {

    private final RoomServiceGrpc.RoomServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoomServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoomServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public Room getRoom(long id) {
        return authGuard.call(() -> stub.getRoom(
                GetRoomRequest.newBuilder().setId(id).build()));
    }

    public List<Room> listRooms() {
        return authGuard.call(() -> stub.listRooms(
                ListRoomsRequest.newBuilder().build()).getRoomsList());
    }

    public Room createRoom(CreateRoomRequest request) {
        return authGuard.call(() -> stub.createRoom(request));
    }

    public Room updateRoom(UpdateRoomRequest request) {
        return authGuard.call(() -> stub.updateRoom(request));
    }

    public void deleteRoom(long id) {
        authGuard.call(() -> stub.deleteRoom(
                DeleteRoomRequest.newBuilder().setId(id).build()));
    }
}
