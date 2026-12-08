package ru.practicum.ewm.auth.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ru.practicum.ewm.auth.dto.ForgotPasswordRequest;
import ru.practicum.ewm.auth.dto.LoginRequest;
import ru.practicum.ewm.auth.dto.MessageResponse;
import ru.practicum.ewm.auth.dto.ResetPasswordRequest;
import ru.practicum.ewm.auth.service.AuthService;
import ru.practicum.ewm.user.dto.UserDto;

import javax.validation.Valid;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/login")
    public UserDto login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/forgot-password")
    public MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return authService.forgotPassword(request);
    }

    @GetMapping("/reset-password/validate")
    public MessageResponse validateResetToken(@RequestParam String token) {
        return authService.validateResetToken(token);
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return authService.resetPassword(request);
    }
}
