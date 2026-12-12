package com.project.authorization_server;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;


@RestController
@RequiredArgsConstructor
public class MemberTokenController {
    private final OAuth2AuthorizationService authorizations;

    record Result<T>(T resultData, HttpStatus status, int errorCode) {
        Result(T data) { this(data, HttpStatus.OK, 0); }
    }

    @PostMapping("/token/verify")
    Result<String> verify(@RequestHeader(value = "Authorization", defaultValue = "") String header) {
        if (!header.startsWith("Bearer ")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        String token = header.substring(7);
        if (token.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var authorization = authorizations.findByToken(token, OAuth2TokenType.ACCESS_TOKEN);
        if (authorization == null || !authorization.getAccessToken().isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return new Result<>("success");
    }
}
