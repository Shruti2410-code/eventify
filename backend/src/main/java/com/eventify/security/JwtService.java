package com.eventify.security;

import com.eventify.entity.Role;
import com.eventify.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

/**
 * Stateless JWT service (PRD §9.1).
 *
 * <p>Claims: {@code sub} (user id as string), {@code email}, {@code role}.
 * Expiry is configured via {@code eventify.jwt.expiry-minutes} (default 24 h).
 * Secret is read from the {@code JWT_SECRET} environment variable.
 */
@Service
@Slf4j
public class JwtService {

    private final SecretKey signingKey;
    private final long expiryMillis;

    public JwtService(
            @Value("${JWT_SECRET}") String jwtSecret,
            @Value("${eventify.jwt.expiry-minutes:1440}") int expiryMinutes) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        this.expiryMillis = (long) expiryMinutes * 60 * 1000;
    }

    /**
     * Generates a signed JWT for the given user.
     */
    public String generateToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expiryMillis)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Extracts the user id (subject) from the token.
     * Returns null if the token is invalid or expired.
     */
    public Long extractUserId(String token) {
        try {
            Claims claims = parseClaims(token);
            return Long.parseLong(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT parse failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extracts the role from the token without a DB round-trip.
     * Used only for quick filtering; authoritative role comes from the DB.
     */
    public Role extractRole(String token) {
        try {
            Claims claims = parseClaims(token);
            return Role.valueOf(claims.get("role", String.class));
        } catch (Exception e) {
            return null;
        }
    }

    public long getExpiryMillis() {
        return expiryMillis;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
