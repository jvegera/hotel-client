package com.hotel.grpc;

import com.hotel.auth.SessionContext;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;

/**
 * Добавляет заголовок Authorization: Bearer <token> к каждому RPC,
 * если в SessionContext есть токен.
 */
public class AuthInterceptor implements ClientInterceptor {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final SessionContext sessionContext;

    public AuthInterceptor(SessionContext sessionContext) {
        this.sessionContext = sessionContext;
    }

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method,
            CallOptions callOptions,
            Channel next) {

        return new ForwardingClientCall.SimpleForwardingClientCall<>(
                next.newCall(method, callOptions)) {
            @Override
            public void start(Listener<RespT> responseListener, Metadata headers) {
                String accessToken = sessionContext.getAccessToken();
                if (accessToken != null) {
                    headers.put(AUTHORIZATION, "Bearer " + accessToken);
                }

                super.start(responseListener, headers);
            }
        };
    }
}