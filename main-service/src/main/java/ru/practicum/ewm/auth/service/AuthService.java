package ru.practicum.ewm.auth.service;

import ru.practicum.ewm.auth.dto.ForgotPasswordRequest;
import ru.practicum.ewm.auth.dto.LoginRequest;
import ru.practicum.ewm.auth.dto.MessageResponse;
import ru.practicum.ewm.auth.dto.ResetPasswordRequest;
import ru.practicum.ewm.user.dto.UserDto;

public interface AuthService {
    UserDto login(LoginRequest request);

    MessageResponse forgotPassword(ForgotPasswordRequest request);

    MessageResponse validateResetToken(String token);

    MessageResponse resetPassword(ResetPasswordRequest request);
}
