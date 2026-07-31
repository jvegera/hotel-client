package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.room.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

public class RoomCategoryServiceClient {

    private final RoomCategoryServiceGrpc.RoomCategoryServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoomCategoryServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoomCategoryServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public RoomCategory getRoomCategory(long id) {
        return authGuard.call(() -> stub.getRoomCategory(
                GetRoomCategoryRequest.newBuilder().setId(id).build()));
    }

    public List<RoomCategory> listRoomCategories() {
        return authGuard.call(() -> stub.listRoomCategories(
                ListRoomCategoriesRequest.newBuilder().build()).getCategoriesList());
    }

    public RoomCategory createRoomCategory(CreateRoomCategoryRequest request) {
        return authGuard.call(() -> stub.createRoomCategory(request));
    }

    public RoomCategory updateRoomCategory(UpdateRoomCategoryRequest request) {
        return authGuard.call(() -> stub.updateRoomCategory(request));
    }

    public void deleteRoomCategory(long id) {
        authGuard.call(() -> stub.deleteRoomCategory(
                DeleteRoomCategoryRequest.newBuilder().setId(id).build()));
    }
}
