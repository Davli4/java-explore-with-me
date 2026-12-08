package ru.practicum.ewm.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.auth.dto.ForgotPasswordRequest;
import ru.practicum.ewm.auth.dto.LoginRequest;
import ru.practicum.ewm.auth.dto.MessageResponse;
import ru.practicum.ewm.auth.dto.ResetPasswordRequest;
import ru.practicum.ewm.auth.model.PasswordResetToken;
import ru.practicum.ewm.auth.repository.PasswordResetTokenRepository;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.user.dto.UserDto;
import ru.practicum.ewm.user.mapper.UserMapper;
import ru.practicum.ewm.user.model.User;
import ru.practicum.ewm.user.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final MailService mailService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Deque<Long>> resetRequests = new ConcurrentHashMap<>();

    @Value("${auth.reset.token-ttl-minutes:60}")
    private long tokenTtlMinutes;

    @Value("${auth.reset.min-interval-seconds:60}")
    private long minIntervalSeconds;

    @Value("${auth.reset.max-per-hour:5}")
    private int maxPerHour;

    @Override
    public UserDto login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(request.getEmail());
        if (found.isEmpty() || found.get().getPasswordHash() == null
                || !passwordEncoder.matches(request.getPassword(), found.get().getPasswordHash())) {
            throw new BadRequestException("Invalid email or password");
        }
        return UserMapper.toUserDto(found.get());
    }

    @Override
    @Transactional
    public MessageResponse forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail();
        checkRateLimit(email.toLowerCase());

        Optional<User> found = userRepository.findByEmail(email);
        if (found.isPresent()) {
            User user = found.get();
            tokenRepository.invalidateUnused(user.getId());

            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

            tokenRepository.save(PasswordResetToken.builder()
                    .user(user)
                    .tokenHash(sha256(token))
                    .expiresAt(LocalDateTime.now().plusMinutes(tokenTtlMinutes))
                    .used(false)
                    .createdOn(LocalDateTime.now())
                    .build());
            mailService.sendPasswordReset(user.getEmail(), user.getName(), token, tokenTtlMinutes);
            log.info("Запрошено восстановление пароля для пользователя id={}", user.getId());
        }
        return new MessageResponse("If this email is registered, a reset link has been sent");
    }

    @Override
    public MessageResponse validateResetToken(String token) {
        getValidToken(token);
        return new MessageResponse("Reset link is valid");
    }

    @Override
    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        PasswordResetToken token = getValidToken(request.getToken());
        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        userRepository.save(user);
        tokenRepository.invalidateUnused(user.getId());
        log.info("Пароль пользователя id={} изменён через восстановление", user.getId());
        return new MessageResponse("Password has been reset");
    }

    private PasswordResetToken getValidToken(String token) {
        PasswordResetToken found = tokenRepository.findByTokenHash(sha256(token))
                .orElseThrow(() -> new BadRequestException("Reset link is invalid or expired"));
        if (found.getUsed() || found.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Reset link is invalid or expired");
        }
        return found;
    }

    private void checkRateLimit(String email) {
        long now = System.currentTimeMillis();
        Deque<Long> times = resetRequests.computeIfAbsent(email, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > 3_600_000L) {
                times.pollFirst();
            }
            if ((!times.isEmpty() && now - times.peekLast() < minIntervalSeconds * 1000L)
                    || times.size() >= maxPerHour) {
                throw new ConflictException("Too many password reset requests, try again later");
            }
            times.addLast(now);
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
