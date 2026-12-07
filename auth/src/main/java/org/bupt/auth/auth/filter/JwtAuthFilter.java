
package org.bupt.auth.auth.filter;

import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.response.JsonResponseWriter;

import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final JsonResponseWriter responseWriter;

    public JwtAuthFilter(
            JwtService jwtService,
            JsonResponseWriter responseWriter) {

        this.jwtService = jwtService;
        this.responseWriter = responseWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException {

        String accessToken = null;

        // 从 Cookie 中读取 Access Token
        Cookie[] cookies = request.getCookies();

        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if ("accessToken".equals(cookie.getName())) {
                    accessToken = cookie.getValue();
                    break;
                }
            }
        }

        // 没有 Token，交给 Spring Security 判断是否需要认证
        if (accessToken == null || accessToken.isBlank()) {
            chain.doFilter(request, response);
            return;
        }

        Jwt jwt;

        try {
            jwt = jwtService.validateAccessToken(accessToken);

        } catch (JwtException | IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            responseWriter.write(response, ErrorCode.UNAUTHORIZED);
            return;

        } catch (
                RedisConnectionFailureException |
                QueryTimeoutException exception) {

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
                        List.of(
                                new SimpleGrantedAuthority("ROLE_" + role)
                        )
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
