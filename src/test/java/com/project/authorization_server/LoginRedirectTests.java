package com.project.authorization_server;

import com.project.authorization_server.config.PasswordUtil;
import com.project.authorization_server.config.SecureConfig;
import com.project.authorization_server.repository.MemberRepository;
import com.project.authorization_server.service.AuthUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.authorization_server.entity.MemberVo;
import java.security.Principal;
import java.time.Instant;
import java.util.Set;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, MemberTokenController.class})
@Import({SecureConfig.class, AuthUserService.class, PasswordUtil.class})
class LoginRedirectTests {
    @Autowired MockMvc mvc;
    @MockBean MemberRepository members;

    @Autowired OAuth2AuthorizationService authorizations;
    @Autowired RegisteredClientRepository clients;
    @Autowired JwtDecoder decoder;
    @Autowired ObjectMapper json;

    @Test
    void oauthTokensUseMemberIdAsSubject() throws Exception {
        var client = clients.findByClientId("spring-oauth2");
        var callback = client.getRedirectUris().iterator().next();
        var request = OAuth2AuthorizationRequest.authorizationCode().authorizationUri("/oauth2/authorize")
                .clientId(client.getClientId()).redirectUri(callback).scopes(Set.of("openid")).build();
        var code = new OAuth2AuthorizationCode("test-code", Instant.now(), Instant.now().plusSeconds(60));
        var principal = new TestingAuthenticationToken("login-name", null, "ROLE_USER");
        authorizations.save(OAuth2Authorization.withRegisteredClient(client).principalName(principal.getName())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE).authorizedScopes(request.getScopes())
                .attribute(Principal.class.getName(), principal)
                .attribute(OAuth2AuthorizationRequest.class.getName(), request).token(code).build());
        when(members.findUserByUserId("login-name")).thenReturn(new MemberVo("member-42"));

        var response = mvc.perform(post("/oauth2/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "authorization_code").param("code", code.getTokenValue())
                        .param("client_id", client.getClientId()).param("client_secret", "spring-oauth2-secret")
                        .param("redirect_uri", callback))
                .andExpect(status().isOk()).andReturn().getResponse();
        var result = json.readTree(response.getContentAsString());
        for (String field : Set.of("access_token", "id_token")) {
            var jwt = decoder.decode(result.required(field).asText());
            assertThat(jwt.getSubject()).isEqualTo("member-42");
            assertThat(jwt.getClaims()).doesNotContainKey("member_id");
        }
        String bearer = "Bearer " + result.required("access_token").asText();
        mvc.perform(get("/userinfo").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sub").value("member-42"));
        mvc.perform(post("/token/verify").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultData").value("success"));
        for (String rejected : Set.of(result.required("id_token").asText(), result.required("refresh_token").asText(), "unknown")) {
            mvc.perform(post("/token/verify").header("Authorization", "Bearer " + rejected))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void formClientCredentialsReachAuthorizationCodeValidation() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/oauth2/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("client_id", "spring-oauth2")
                        .param("client_secret", "spring-oauth2-secret")
                        .param("grant_type", "authorization_code")
                        .param("code", "unused-test-code")
                        .param("redirect_uri", "http://localhost:8080/oauth/callback/oauth2"))
                .andExpect(status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.error").value("invalid_grant"));
    }

    @Test
    void devToolsProbePreservesTheOriginalLoginDestination() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(get("/oauth2/authorize").param("response_type", "code").param("client_id", "spring-oauth2")
                .param("redirect_uri", "http://localhost:8080/oauth/callback/oauth2").param("scope", "openid").session(session).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection());

        var result = mvc.perform(get("/.well-known/appspecific/com.chrome.devtools.json").session(session))
                .andExpect(status().isNotFound()).andReturn();

        var saved = new HttpSessionRequestCache().getRequest(result.getRequest(), result.getResponse());
        assertThat(saved.getRedirectUrl()).startsWith("http://localhost/oauth2/authorize");
    }
}
