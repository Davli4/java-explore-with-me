package ru.practicum.ewm.auth.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import ru.practicum.ewm.auth.dto.ForgotPasswordRequest;
import ru.practicum.ewm.auth.dto.LoginRequest;
import ru.practicum.ewm.auth.dto.ResetPasswordRequest;
import ru.practicum.ewm.auth.model.PasswordResetToken;
import ru.practicum.ewm.auth.repository.PasswordResetTokenRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.user.model.User;
import ru.practicum.ewm.user.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DataJpaTest
@ContextConfiguration(classes = ru.practicum.ewm.testsupport.JpaTestConfig.class)
@Import(AuthServiceImpl.class)
class AuthServiceTest {
    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @MockBean
    private MailService mailService;

    private User user;

    @BeforeEach
    void setUp() {
        @SuppressWarnings("unchecked")
        Map<String, ?> limiter = (Map<String, ?>) ReflectionTestUtils.getField(authService, "resetRequests");
        limiter.clear();
        user = userRepository.save(User.builder().name("Анна").email("anna@mail.by").build());
    }

    private String requestReset() {
        authService.forgotPassword(new ForgotPasswordRequest("anna@mail.by"));
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPasswordReset(eq("anna@mail.by"), eq("Анна"), token.capture(), eq(60L));
        return token.getValue();
    }

    private String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    @Test
    void forgotPasswordStoresHashNotRawTokenAndSendsLink() throws Exception {
        String token = requestReset();

        assertEquals(1, tokenRepository.count());
        PasswordResetToken stored = tokenRepository.findAll().get(0);
        assertNotEquals(token, stored.getTokenHash());
        assertEquals(sha256(token), stored.getTokenHash());
        assertFalse(stored.getUsed());
        assertTrue(stored.getExpiresAt().isAfter(LocalDateTime.now()));
    }

    @Test
    void forgotPasswordForUnknownEmailDoesNotRevealExistence() {
        var response = authService.forgotPassword(new ForgotPasswordRequest("nobody@mail.by"));

        assertNotNull(response.getMessage());
        assertEquals(0, tokenRepository.count());
        verifyNoInteractions(mailService);
    }

    @Test
    void forgotPasswordIsRateLimited() {
        authService.forgotPassword(new ForgotPasswordRequest("anna@mail.by"));

        assertThrows(ConflictException.class,
                () -> authService.forgotPassword(new ForgotPasswordRequest("anna@mail.by")));
    }

    @Test
    void resetPasswordChangesHashAndAllowsLogin() {
        String token = requestReset();

        authService.resetPassword(new ResetPasswordRequest(token, "new-password-123"));

        User updated = userRepository.findById(user.getId()).orElseThrow();
        assertNotNull(updated.getPasswordHash());
        assertTrue(new BCryptPasswordEncoder().matches("new-password-123", updated.getPasswordHash()));
        assertTrue(tokenRepository.findAll().get(0).getUsed());

        var dto = authService.login(new LoginRequest("anna@mail.by", "new-password-123"));
        assertEquals(user.getId(), dto.getId());
        assertTrue(dto.getHasPassword());
    }

    @Test
    void usedTokenCannotBeReused() {
        String token = requestReset();
        authService.resetPassword(new ResetPasswordRequest(token, "new-password-123"));

        assertThrows(BadRequestException.class,
                () -> authService.resetPassword(new ResetPasswordRequest(token, "another-password-1")));
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        tokenRepository.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(sha256("expired-token"))
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .used(false)
                .createdOn(LocalDateTime.now().minusHours(2))
                .build());

        assertThrows(BadRequestException.class,
                () -> authService.resetPassword(new ResetPasswordRequest("expired-token", "new-password-123")));
    }

    @Test
    void loginWithWrongPasswordIsRejected() {
        String token = requestReset();
        authService.resetPassword(new ResetPasswordRequest(token, "new-password-123"));

        assertThrows(BadRequestException.class,
                () -> authService.login(new LoginRequest("anna@mail.by", "wrong-password")));
    }

    @Test
    void validateResetTokenReflectsState() {
        String token = requestReset();
        assertNotNull(authService.validateResetToken(token).getMessage());

        authService.resetPassword(new ResetPasswordRequest(token, "new-password-123"));
        assertThrows(BadRequestException.class, () -> authService.validateResetToken(token));
    }
}
