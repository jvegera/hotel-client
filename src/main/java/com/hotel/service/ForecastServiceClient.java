package com.hotel.service;

import com.google.protobuf.Empty;
import com.hotel.auth.AuthGuard;
import com.hotel.forecast.grpc.ForecastServiceGrpc;
import com.hotel.forecast.grpc.ForecastSnapshot;
import io.grpc.ManagedChannel;

public class ForecastServiceClient {

    private final ForecastServiceGrpc.ForecastServiceBlockingStub stub;
    private final AuthGuard authGuard;

    public ForecastServiceClient(ManagedChannel channel, AuthGuard authGuard) {
        this.stub = ForecastServiceGrpc.newBlockingStub(channel);
        this.authGuard = authGuard;
    }

    public ForecastSnapshot getLatestPrediction() {
        return authGuard.call(() -> stub.getLatestPrediction(Empty.getDefaultInstance()));
    }

    public ForecastSnapshot createNewPrediction() {
        return authGuard.call(() -> stub.createNewPrediction(Empty.getDefaultInstance()));
    }
}
