package org.example.sclab5.user.service;

import java.util.List;
import org.example.sclab5.user.dto.LoginRequest;
import org.example.sclab5.user.dto.LoginResponse;
import org.example.sclab5.user.dto.RegisterRequest;
import org.example.sclab5.user.dto.UserDto;
import org.example.sclab5.user.entity.UserEntity;
import org.example.sclab5.user.exception.BusinessException;
import org.example.sclab5.user.exception.ForbiddenException;
import org.example.sclab5.user.exception.ResourceNotFoundException;
import org.example.sclab5.user.exception.UnauthorizedException;
import org.example.sclab5.user.repository.UserRepository;
import org.example.sclab5.user.security.AuthenticatedUser;
import org.example.sclab5.user.security.JwtService;
import org.example.sclab5.user.security.PasswordService;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final JwtService jwtService;

    public UserService(
            UserRepository userRepository,
            PasswordService passwordService,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.jwtService = jwtService;
    }

    @Transactional
    public UserDto register(RegisterRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException("username_taken", "Username is already registered");
        }
        String hash = passwordService.hashPassword(request.password());
        UserEntity saved = userRepository.save(new UserEntity(
                request.name().trim(),
                username,
                hash,
                "user"
        ));
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        UserEntity user = userRepository.findByUsername(request.username().trim())
                .orElseThrow(() -> new UnauthorizedException("Invalid username or password"));
        if (!passwordService.verifyPassword(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid username or password");
        }
        List<String> roles = List.of(user.getRole());
        String token = jwtService.generateAccessToken(user.getId(), user.getUsername(), roles);
        return new LoginResponse(token, "Bearer", user.getId(), user.getUsername(), roles);
    }

    @Transactional(readOnly = true)
    public List<UserDto> getAllUsers(AuthenticatedUser actor) {
        if (!actor.isAdmin() && !actor.isAuditor()) {
            throw new ForbiddenException("Insufficient privileges");
        }
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserDto getUserById(Long userId, AuthenticatedUser actor) {
        if (!actor.isAdmin() && !actor.isAuditor() && !actor.userId().equals(userId)) {
            throw new ResourceNotFoundException("User with id " + userId + " not found");
        }
        return toDto(findOrThrow(userId));
    }

    @Transactional
    public UserDto updateRole(Long userId, String role, AuthenticatedUser actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("Insufficient privileges");
        }
        UserEntity user = findOrThrow(userId);
        user.setRole(role);
        return toDto(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(Long userId, AuthenticatedUser actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("Insufficient privileges");
        }
        userRepository.delete(findOrThrow(userId));
    }

    private UserEntity findOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with id " + userId + " not found"));
    }

    private UserDto toDto(UserEntity entity) {
        return new UserDto(entity.getId(), entity.getUsername(), entity.getName(), entity.getRole());
    }
}
