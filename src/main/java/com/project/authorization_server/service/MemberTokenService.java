package com.project.authorization_server.service;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jwt.*;
import com.project.authorization_server.repository.ServiceSecureRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.text.ParseException;
import java.time.Instant;
import java.util.*;

@Service
public class MemberTokenService {
    public record Tokens(String memberId, String accessToken, String refreshToken) {}
    private record SigningKeys(RSAPublicKey publicKey, RSAPrivateKey privateKey) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long ACCESS_SECONDS = 3600;
    private static final String ISSUER = "jungs.com";
    private static final String REFRESH_PREFIX = "auth:rt:";
    private static final String ACCESS_PREFIX = "auth:at:";
    private static final DefaultRedisScript<Long> STORE = new DefaultRedisScript<>("""
            if #KEYS == 4 and redis.call('GET', KEYS[4]) ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[3])
            redis.call('LPUSH', KEYS[2], ARGV[2])
            redis.call('LTRIM', KEYS[2], 0, 4)
            redis.call('EXPIRE', KEYS[2], ARGV[3])
            redis.call('SET', KEYS[3], ARGV[1], 'EX', 604800)
            if #KEYS == 4 then redis.call('DEL', KEYS[4]) end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ServiceSecureRepository repository;
    private SigningKeys keys;

    public MemberTokenService(StringRedisTemplate redis, ServiceSecureRepository repository) {
        this.redis = redis;
        this.repository = repository;
    }

    private synchronized SigningKeys keys() {
        if (keys == null) {
            var row = repository.findById("auth").orElseThrow();
            try {
                var rsa = KeyFactory.getInstance("RSA");
                var decoder = Base64.getDecoder();
                keys = new SigningKeys((RSAPublicKey) rsa.generatePublic(new X509EncodedKeySpec(decoder.decode(row.getPublicKey()))),
                        (RSAPrivateKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(decoder.decode(row.getPrivateKey()))));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("Invalid auth service key", e);
            }
        }
        return keys;
    }

    public String publicKey() {
        return Base64.getEncoder().encodeToString(keys().publicKey().getEncoded());
    }

    public Tokens issue(String memberId, String previousRefreshToken) {
        var now = Instant.now();
        var jti = UUID.randomUUID().toString();
        var claims = new JWTClaimsSet.Builder().subject(memberId).issuer(ISSUER).jwtID(jti)
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(ACCESS_SECONDS))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS512), claims);
        try {
            jwt.sign(new RSASSASigner(keys().privateKey()));
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not sign member token", e);
        }
        byte[] bytes = new byte[64];
        RANDOM.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String access = jwt.serialize();
        var redisKeys = new ArrayList<>(List.of(jti, ACCESS_PREFIX + memberId, REFRESH_PREFIX + refresh));
        if (previousRefreshToken != null) {
            redisKeys.add(REFRESH_PREFIX + previousRefreshToken);
        }
        if (!Long.valueOf(1).equals(redis.execute(STORE, redisKeys, memberId, access, Long.toString(ACCESS_SECONDS)))) {
            throw invalidToken();
        }
        return new Tokens(memberId, access, refresh);
    }

    public void verify(String token) {
        try {
            var jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.RS512.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new RSASSAVerifier(keys().publicKey()))) {
                throw invalidToken();
            }
            var claims = jwt.getJWTClaimsSet();
            String member = claims.getSubject();
            if (!ISSUER.equals(claims.getIssuer()) || member == null || claims.getJWTID() == null
                    || claims.getExpirationTime() == null || !claims.getExpirationTime().after(new Date())
                    || !member.equals(redis.opsForValue().get(claims.getJWTID()))) {
                throw invalidToken();
            }
            var recent = redis.opsForList().range(ACCESS_PREFIX + member, 0, 4);
            if (recent == null || !recent.contains(token)) throw invalidToken();
        } catch (ParseException | JOSEException e) {
            throw invalidToken();
        }
    }

    private static ResponseStatusException invalidToken() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
