package com.learningplatform.user;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.learningplatform.error.FieldException;
import com.learningplatform.user.dto.ChangePasswordRequest;
import com.learningplatform.user.dto.CreateUserRequest;
import com.learningplatform.user.dto.DeleteUserRequest;
import com.learningplatform.user.dto.UpdateUserRequest;
import com.learningplatform.user.dto.UserResponse;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    @Transactional
    public UserResponse register(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw emailInUse();
        }

        User user = User.builder()
                .email(request.email())
                .firstName(request.firstName())
                .lastName(request.lastName())
                .password(passwordEncoder.encode(request.password()))
                .build();
        try {
            return UserResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            // Someone registered the same email after the check above.
            throw emailInUse();
        }
    }

    @Transactional
    public UserResponse get(UUID id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request) {
        User user = find(id);
        if (request.firstName() != null) {
            user.setFirstName(request.firstName());
        }
        if (request.lastName() != null) {
            user.setLastName(request.lastName());
        }
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(UUID id, ChangePasswordRequest request) {
        User user = find(id);
        requirePassword(user, request.currentPassword(), "currentPassword");
        user.setPassword(passwordEncoder.encode(request.newPassword()));
    }

    @Transactional
    public void delete(UUID id, DeleteUserRequest request) {
        User user = find(id);
        requirePassword(user, request.password(), "password");
        userRepository.delete(user);
        events.publishEvent(new UserDeletedEvent(id));
    }

    private User find(UUID id) {
        return userRepository.findById(id).orElseThrow(AccountGoneException::new);
    }

    private void requirePassword(User user, String password, String field) {
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new FieldException(HttpStatus.BAD_REQUEST, field, "Password is incorrect");
        }
    }

    private static FieldException emailInUse() {
        return new FieldException(HttpStatus.CONFLICT, "email", "An account with this email already exists");
    }
}
