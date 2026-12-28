package com.kommhub.controller.web;

import com.kommhub.model.db.User;
import com.kommhub.model.dto.request.LoginRequest;
import com.kommhub.model.dto.response.ErrorResponse;
import com.kommhub.security.CustomUserDetails;
import com.kommhub.security.CustomUserDetailsService;
import com.kommhub.security.SecurityUtil;
import com.kommhub.security.WebSessionAuthenticator;
import com.kommhub.service.auth.AuthService;
import com.kommhub.service.server.InviteService;
import com.kommhub.service.auth.LoginThrottle;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;
import java.util.NoSuchElementException;

/**
 * The invite link's page. It is public, and a visitor can sign in without leaving it: the same website session as the
 * rest of the site, with its CSRF protection.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class InvitePageController {

    private final AuthService authService;
    private final InviteService inviteService;
    private final SecurityUtil securityUtil;
    private final CustomUserDetailsService userDetailsService;
    private final WebSessionAuthenticator sessionAuthenticator;

    @GetMapping("/invite/{code}")
    public String invitePage(@PathVariable String code, Model model) {
        model.addAttribute("inviteCode", code);
        model.addAttribute("currentUsername",
                SecurityContextHolder.getContext().getAuthentication() != null
                        && SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof CustomUserDetails details
                        ? details.getUser().getUsername() : "");
        return "invite";
    }

    @PostMapping("/invite/{code}/login")
    @ResponseBody
    public ResponseEntity<?> login(@RequestParam String username, @RequestParam String password,
                                   HttpServletRequest request, HttpServletResponse response) {
        try {
            User user = authService.login(LoginRequest.builder().username(username).password(password).build());
            sessionAuthenticator.authenticate(userDetailsService.loadUserById(user.getUserId()), request, response);
            return ResponseEntity.ok(Map.of("username", user.getUsername()));
        } catch (DisabledException e) {
            return ErrorResponse.of(HttpStatus.FORBIDDEN, "Email not verified. Please check your inbox.");
        } catch (LoginThrottle.TooManyAttemptsException e) {
            return ErrorResponse.of(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        } catch (BadCredentialsException e) {
            return ErrorResponse.of(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
    }

    @PostMapping("/invite/{code}/join")
    @ResponseBody
    public ResponseEntity<?> join(@PathVariable String code) {
        if (SecurityContextHolder.getContext().getAuthentication() == null
                || !(SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof CustomUserDetails)) {
            return ErrorResponse.of(HttpStatus.UNAUTHORIZED, "Please log in again.");
        }
        try {
            String serverName = inviteService.useInvite(securityUtil.getCurrentUserId(), code);
            return ResponseEntity.ok(Map.of("serverName", serverName));
        } catch (NoSuchElementException e) {
            return ErrorResponse.of(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (IllegalStateException e) {
            return ErrorResponse.of(HttpStatus.GONE, e.getMessage());
        } catch (IllegalArgumentException e) {
            return ErrorResponse.of(HttpStatus.CONFLICT, e.getMessage());
        }
    }
}
