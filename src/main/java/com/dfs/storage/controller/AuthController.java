package com.dfs.storage.controller;

import com.dfs.storage.dto.AuthDtos;
import com.dfs.storage.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Demo authentication endpoint backed by a single configured user
 * (see dfs.auth.username / dfs.auth.password-hash in application.yml).
 * Swap this out for a real user store (JPA-backed UserDetailsService)
 * before using this in production.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Value("${dfs.auth.username}")
    private String configuredUsername;

    @Value("${dfs.auth.password-hash}")
    private String configuredPasswordHash;

    public AuthController(JwtService jwtService, PasswordEncoder passwordEncoder) {
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        boolean usernameMatches = configuredUsername.equals(request.username());
        boolean passwordMatches = passwordEncoder.matches(request.password(), configuredPasswordHash);

        if (!usernameMatches || !passwordMatches) {
            return ResponseEntity.status(401).body("Invalid credentials");
        }

        String token = jwtService.generateToken(request.username());
        return ResponseEntity.ok(new AuthDtos.LoginResponse(token, "Bearer"));
    }
}
