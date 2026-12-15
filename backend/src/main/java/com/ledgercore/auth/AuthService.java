package com.ledgercore.auth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.auth.dto.LoginRequest;
import com.ledgercore.auth.dto.RegisterRequest;
import com.ledgercore.auth.dto.TokenResponse;
import com.ledgercore.auth.dto.UserResponse;
import com.ledgercore.auth.security.JwtService;
import com.ledgercore.common.exception.ConflictException;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.common.sql.SqlErrors;
import com.ledgercore.user.EmailNormalizer;
import com.ledgercore.user.User;
import com.ledgercore.user.UserRepository;

@Service
public class AuthService {

    public static final String EMAIL_ALREADY_REGISTERED = "EMAIL_ALREADY_REGISTERED";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /**
     * Compared against when the email is unknown, so a login for a missing user costs the same
     * BCrypt time as one for a real user. Without it, response time reveals which emails exist.
     */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("timing-equaliser-" + UUID.randomUUID());
    }

    /** Self-registration always creates a USER: the app role can't even insert the role column. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = EmailNormalizer.normalize(request.email());
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName().trim());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two concurrent registrations with the same email: the unique index decides.
            if (SqlErrors.isUniqueViolation(e, "users_email_lower_uq")) {
                throw emailTaken();
            }
            throw e;
        }
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        Optional<User> found = users.findByEmail(EmailNormalizer.normalize(request.email()));
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (found.isEmpty() || !passwordMatches || !found.get().isEnabled()) {
            throw new InvalidCredentialsException();
        }
        JwtService.IssuedToken token = jwtService.issue(found.get());
        return new TokenResponse(token.value(), "Bearer", token.expiresInSeconds());
    }

    @Transactional(readOnly = true)
    public UserResponse me(UUID userId) {
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private static ConflictException emailTaken() {
        return new ConflictException(EMAIL_ALREADY_REGISTERED, "An account with this email already exists.");
    }
}
