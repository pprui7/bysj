
package org.bupt.auth.auth.filter;

import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.response.JsonResponseWriter;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.dao.QueryTimeoutException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final JsonResponseWriter responseWriter;

    public JwtAuthFilter(JwtService jwtService, JsonResponseWriter responseWriter) {
        this.jwtService = jwtService;
        this.responseWriter = responseWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }

        Jwt jwt;
        try {
            jwt = jwtService.validateAccessToken(header.substring(7));
        } catch (JwtException | IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            responseWriter.write(response, ErrorCode.UNAUTHORIZED);
            return;
        } catch (RedisConnectionFailureException | QueryTimeoutException exception) {
            SecurityContextHolder.clearContext();
            responseWriter.write(response, ErrorCode.SERVICE_UNAVAILABLE);
            return;
        }

        String userId = jwt.getSubject();
        String role = jwt.getClaimAsString("role");

        var authentication =
                new UsernamePasswordAuthenticationToken(
                        userId,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();

        return path.equals("/auth/login") || path.equals("/auth/refresh");
    }
}