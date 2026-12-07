package org.example.sclab5.user.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.example.sclab5.user.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

@Component
public class GrpcServerRunner implements SmartLifecycle {

    private final int grpcPort;
    private final AuthServiceImpl authServiceImpl;
    private final JwtService jwtService;
    private Server server;
    private boolean running = false;

    public GrpcServerRunner(
            @Value("${app.grpc.port:9090}") int grpcPort,
            AuthServiceImpl authServiceImpl,
            JwtService jwtService
    ) {
        this.grpcPort = grpcPort;
        this.authServiceImpl = authServiceImpl;
        this.jwtService = jwtService;
    }

    @Override
    public void start() {
        if (grpcPort <= 0) {
            running = true;
            return;
        }
        Map<String, Set<String>> methodRolesMap = Map.of(
                "auth.AuthService/ValidateToken", Set.of("user", "auditor", "admin")
        );
        RBACServerInterceptor rbacInterceptor =
                new RBACServerInterceptor(methodRolesMap, jwtService);
        try {
            server = ServerBuilder.forPort(grpcPort)
                    .addService(authServiceImpl)
                    .intercept(rbacInterceptor)
                    .build()
                    .start();
            running = true;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start gRPC server on port " + grpcPort, ex);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
        }
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
