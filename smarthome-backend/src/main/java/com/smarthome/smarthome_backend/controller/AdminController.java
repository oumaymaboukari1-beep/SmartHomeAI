package com.smarthome.smarthome_backend.controller;

import com.smarthome.smarthome_backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final UserRepository users;

    public AdminController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/users")
    public List<UserResponse> users() {
        return users.findAll().stream().map(user ->
                new UserResponse(user.getId(), user.getFirstname(), user.getLastname(), user.getEmail(),
                        user.getRole(), user.getCreatedAt())).toList();
    }

    @PutMapping("/users/{id}/role")
    public UserResponse updateRole(@PathVariable Long id, @Valid @RequestBody RoleRequest request,
                                   Authentication authentication) {
        var user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot change their own role");
        }
        String role = request.role() == null ? "" : request.role().toUpperCase();
        if (!List.of("USER", "ADMIN").contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role must be USER or ADMIN");
        }
        user.setRole(role);
        users.save(user);
        return new UserResponse(user.getId(), user.getFirstname(), user.getLastname(), user.getEmail(),
                user.getRole(), user.getCreatedAt());
    }

    @DeleteMapping("/users/{id}")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@PathVariable Long id, Authentication authentication) {
        var user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot delete their own account");
        }
        users.delete(user);
    }

    public record UserResponse(Long id, String firstname, String lastname, String email,
                                String role, java.time.LocalDateTime createdAt) {}
    public record RoleRequest(@NotBlank String role) {}
}
