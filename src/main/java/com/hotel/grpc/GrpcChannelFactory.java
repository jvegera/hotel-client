package com.hotel.grpc;

import io.grpc.ClientInterceptor;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

/**
 * Создаёт ManagedChannel к Envoy-прокси.
 * Один канал на всё приложение.
 */
public class GrpcChannelFactory {

    public static ManagedChannel create(String host, int port, ClientInterceptor... interceptors) {
        ManagedChannelBuilder<?> builder = ManagedChannelBuilder
                .forAddress(host, port)
                .usePlaintext(); // TODO: для прода — TLS
        for (ClientInterceptor interceptor : interceptors) {
            builder.intercept(interceptor);
        }
        return builder.build();
    }
}