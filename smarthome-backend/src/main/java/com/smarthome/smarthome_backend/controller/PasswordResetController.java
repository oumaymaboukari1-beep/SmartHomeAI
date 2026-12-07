package com.smarthome.smarthome_backend.controller;

import com.smarthome.smarthome_backend.service.PasswordResetService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResetRequestResponse request(@Valid @RequestBody ResetRequest request) {
        passwordResetService.requestReset(request.email());
        return new ResetRequestResponse("If the account exists, a reset link has been sent.");
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody ResetConfirmation request) {
        passwordResetService.resetPassword(request.token(), request.newPassword());
    }

    public record ResetRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record ResetConfirmation(
            @NotBlank @Size(max = 128) String token,
            @NotBlank @Size(min = 8, max = 72) String newPassword) {}
    public record ResetRequestResponse(String message) {}
}
