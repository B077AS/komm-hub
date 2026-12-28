package com.kommhub.security;

import com.google.gson.Gson;
import com.kommhub.model.dto.response.ErrorResponse;
import com.kommhub.service.auth.AppSessions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Authenticates the app's API requests by their session token, see {@link AppSessions}. */
@Component
@RequiredArgsConstructor
public class AppSessionFilter extends OncePerRequestFilter {

    private final Gson gson;
    private final AppSessions sessions;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            var session = sessions.find(header.substring(7));
            if (session.isEmpty()) {
                // The app looks for "expired" to know that logging in again will help
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write(gson.toJson(ErrorResponse.builder()
                        .message("Session expired. Please login again.")
                        .error("TOKEN_EXPIRED")
                        .status(401)
                        .build()));
                return;
            }
            UserDetails userDetails = userDetailsService.loadUserById(session.get().userId());
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }
        filterChain.doFilter(request, response);
    }
}
