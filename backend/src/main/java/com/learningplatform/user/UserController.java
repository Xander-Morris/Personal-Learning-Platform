package com.learningplatform.user;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.user.dto.ChangePasswordRequest;
import com.learningplatform.user.dto.CreateUserRequest;
import com.learningplatform.user.dto.DeleteUserRequest;
import com.learningplatform.user.dto.UpdateUserRequest;
import com.learningplatform.user.dto.UserResponse;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @PostMapping
    public ResponseEntity<UserResponse> register(@Valid @RequestBody CreateUserRequest request) {
        UserResponse response = userService.register(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    public UserResponse getCurrentUser(Principal principal) {
        return userService.get(userId(principal));
    }

    @PatchMapping("/me")
    public UserResponse updateCurrentUser(Principal principal, @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(userId(principal), request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Principal principal, @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(userId(principal), request);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCurrentUser(Principal principal, @Valid @RequestBody DeleteUserRequest request,
            HttpServletRequest httpRequest) throws ServletException {
        userService.delete(userId(principal), request);
        httpRequest.logout();
    }

    // LoginUserDetailsService makes the user's ID the name of the signed-in principal.
    private static UUID userId(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
