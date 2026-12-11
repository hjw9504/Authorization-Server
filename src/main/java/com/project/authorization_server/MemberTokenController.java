package com.project.authorization_server;

import com.project.authorization_server.config.PasswordUtil;
import com.project.authorization_server.repository.MemberRepository;
import com.project.authorization_server.service.MemberTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class MemberTokenController {
    private final MemberTokenService tokens;
    private final MemberRepository members;
    private final PasswordUtil passwords;

    record Login(String userId, String userPw) {}
    record Refresh(String memberId) {}
    record Result<T>(T resultData, HttpStatus status, int errorCode) {
        Result(T data) { this(data, HttpStatus.OK, 0); }
    }

    @PostMapping(value = "/user/login", consumes = "application/json")
    Result<MemberTokenService.Tokens> login(@RequestBody Login request) {
        var member = members.findUserByUserId(request.userId());
        if (member == null || request.userPw() == null || !passwords.encode(request.userPw()).equals(member.getUserPw())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return new Result<>(tokens.issue(member.getMemberId(), null));
    }

    @PostMapping(value = "/token/refresh", consumes = "application/json")
    Result<MemberTokenService.Tokens> refresh(@RequestHeader("X-Refresh-Token") String token, @RequestBody Refresh request) {
        if (request.memberId() == null || members.findUserByMemberId(request.memberId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return new Result<>(tokens.issue(request.memberId(), token));
    }

    @GetMapping("/token/public-key")
    Result<Map<String, String>> publicKey() {
        return new Result<>(Map.of("publicKey", tokens.publicKey()));
    }

    @PostMapping("/token/verify")
    Result<String> verify(@RequestHeader(value = "Authorization", defaultValue = "") String header) {
        if (!header.startsWith("Bearer ")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        tokens.verify(header.substring(7));
        return new Result<>("success");
    }
}
