package com.hotel.service;

import com.hotel.auth.AuthGuard;
import com.hotel.user.v1.*;
import io.grpc.ManagedChannel;

import java.util.List;

/**
 * Клиент для RoleService gRPC.
 * Оборачивается в AuthGuard — все методы требуют авторизации (роль ADMIN).
 */
public class RoleServiceClient {

    private final RoleServiceGrpc.RoleServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public RoleServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = RoleServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public RoleResponse createRole(String name) {
        return authGuard.call(() -> stub.createRole(
                CreateRoleRequest.newBuilder().setName(name).build()));
    }

    public RoleResponse getRole(long id) {
        return authGuard.call(() -> stub.getRole(
                GetRoleRequest.newBuilder().setId(id).build()));
    }

    public List<RoleResponse> listRoles() {
        ListRolesResponse resp = authGuard.call(() -> stub.listRoles(
                ListRolesRequest.newBuilder().build()));
        return resp.getRolesList();
    }

    public void deleteRole(long id) {
        authGuard.call(() -> stub.deleteRole(
                DeleteRoleRequest.newBuilder().setId(id).build()));
    }

    public void assignRole(long userId, long roleId) {
        authGuard.call(() -> stub.assignRole(
                AssignRoleRequest.newBuilder()
                        .setUserId(userId)
                        .setRoleId(roleId)
                        .build()));
    }

    public void revokeRole(long userId, long roleId) {
        authGuard.call(() -> stub.revokeRole(
                RevokeRoleRequest.newBuilder()
                        .setUserId(userId)
                        .setRoleId(roleId)
                        .build()));
    }
}
