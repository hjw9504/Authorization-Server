package com.project.authorization_server;

import com.project.authorization_server.service.MemberTokenService.Tokens;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Slf4j
@Controller
public class AuthController {
    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String getMemberPage(HttpSession session, Model model) {
        model.addAttribute("tokens", session.getAttribute(Tokens.class.getName()));
        return "member";
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_PLAIN_VALUE)
    @ResponseBody
    public String getMainPage() {
        log.info("Main Page");
        return "Hello";
    }

    @GetMapping("/admin")
    @ResponseBody
    public String getAdminPage() {
        return "Admin";
    }

    @GetMapping("/init")
    @ResponseBody
    public String getInitPage() {
        log.info("Init Page");
        return "Init";
    }
}
