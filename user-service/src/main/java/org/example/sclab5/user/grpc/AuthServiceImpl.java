package org.example.sclab5.user.grpc;

import io.grpc.stub.StreamObserver;
import org.example.sclab5.proto.AuthServiceGrpc;
import org.example.sclab5.proto.ValidateTokenRequest;
import org.example.sclab5.proto.ValidateTokenResponse;
import org.example.sclab5.user.repository.UserRepository;
import org.example.sclab5.user.security.AuthenticatedUser;
import org.example.sclab5.user.security.JwtService;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl extends AuthServiceGrpc.AuthServiceImplBase {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public AuthServiceImpl(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    public void validateToken(
            ValidateTokenRequest request,
            StreamObserver<ValidateTokenResponse> responseObserver
    ) {
        ValidateTokenResponse.Builder response = ValidateTokenResponse.newBuilder();
        try {
            AuthenticatedUser user = jwtService.parseAccessToken(request.getToken());
            boolean exists = userRepository.existsById(user.userId());
            if (exists) {
                response.setIsValid(true)
                        .setUserId(String.valueOf(user.userId()))
                        .addAllRoles(user.roles());
            } else {
                response.setIsValid(false);
            }
        } catch (Exception ex) {
            response.setIsValid(false);
        }
        responseObserver.onNext(response.build());
        responseObserver.onCompleted();
    }
}
