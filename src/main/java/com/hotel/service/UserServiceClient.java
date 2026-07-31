package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.user.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

/**
 * Клиент для UserService gRPC.
 * Оборачивается в AuthGuard — все методы требуют авторизации.
 */
public class UserServiceClient {

    private final UserServiceGrpc.UserServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public UserServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = UserServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public UserResponse getUser(long id) {
        return authGuard.call(() -> stub.getUser(
                GetUserRequest.newBuilder().setId(id).build()));
    }

    public List<UserResponse> listUsers() {
        ListUsersResponse resp = authGuard.call(() -> stub.listUsers(
                ListUsersRequest.newBuilder().build()));
        return resp.getUsersList();
    }

    public UserResponse updateUser(long id, String firstName, String lastName) {
        return authGuard.call(() -> stub.updateUser(
                UpdateUserRequest.newBuilder()
                        .setId(id)
                        .setFirstName(firstName)
                        .setLastName(lastName)
                        .build()));
    }

    public void deleteUser(long id) {
        authGuard.call(() -> stub.deleteUser(
                DeleteUserRequest.newBuilder().setId(id).build()));
    }
}
