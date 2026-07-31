package com.hotel.service;

import com.google.protobuf.Empty;
import com.hotel.analytics.grpc.AnalyticsServiceGrpc;
import com.hotel.analytics.grpc.AnalyticsSnapshot;
import com.hotel.auth.AuthGuard;
import io.grpc.ManagedChannel;

public class AnalyticsServiceClient {

    private final AnalyticsServiceGrpc.AnalyticsServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public AnalyticsServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = AnalyticsServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public AnalyticsSnapshot getLatestSnapshot() {
        return authGuard.call(() -> stub.getLatestSnapshot(Empty.getDefaultInstance()));
    }

    public AnalyticsSnapshot createNewSnapshot() {
        return authGuard.call(() -> stub.createNewSnapshot(Empty.getDefaultInstance()));
    }
}
