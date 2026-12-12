package com.project.authorization_server;

import com.project.authorization_server.config.PasswordUtil;
import com.project.authorization_server.config.SecureConfig;
import com.project.authorization_server.repository.MemberRepository;
import com.project.authorization_server.service.AuthUserService;
import com.project.authorization_server.service.MemberTokenService;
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

@WebMvcTest(AuthController.class)
@Import({SecureConfig.class, AuthUserService.class, PasswordUtil.class})
class LoginRedirectTests {
    @Autowired MockMvc mvc;
    @MockBean MemberRepository members;
    @MockBean MemberTokenService tokens;

    @Test
    void devToolsProbePreservesTheOriginalLoginDestination() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(get("/admin").session(session).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection());

        var result = mvc.perform(get("/.well-known/appspecific/com.chrome.devtools.json").session(session))
                .andExpect(status().isNotFound()).andReturn();

        var saved = new HttpSessionRequestCache().getRequest(result.getRequest(), result.getResponse());
        assertThat(saved.getRedirectUrl()).startsWith("http://localhost/admin");
    }
}
