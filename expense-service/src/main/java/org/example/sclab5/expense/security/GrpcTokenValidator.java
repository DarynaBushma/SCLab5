package org.example.sclab5.expense.security;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.example.sclab5.proto.AuthServiceGrpc;
import org.example.sclab5.proto.ValidateTokenRequest;
import org.example.sclab5.proto.ValidateTokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GrpcTokenValidator implements TokenValidator {

    private static final Metadata.Key<String> AUTHORIZATION_KEY =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final ManagedChannel channel;
    private final AuthServiceGrpc.AuthServiceBlockingStub stub;

    public GrpcTokenValidator(
            @Value("${app.user-service.grpc-host:localhost}") String host,
            @Value("${app.user-service.grpc-port:9090}") int port
    ) {
        this.channel = ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();
        this.stub = AuthServiceGrpc.newBlockingStub(channel);
    }

    @Override
    public Optional<AuthenticatedUser> validateToken(String token) {
        Metadata metadata = new Metadata();
        metadata.put(AUTHORIZATION_KEY, "Bearer " + token);
        AuthServiceGrpc.AuthServiceBlockingStub callStub = stub
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
        try {
            ValidateTokenResponse response = callStub.validateToken(
                    ValidateTokenRequest.newBuilder().setToken(token).build()
            );
            if (!response.getIsValid()) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedUser(
                    Long.parseLong(response.getUserId()),
                    response.getRolesList()
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    @PreDestroy
    public void shutdown() {
        channel.shutdown();
    }
}
