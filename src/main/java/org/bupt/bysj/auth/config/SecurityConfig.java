package org.bupt.bysj.auth.config;

import jakarta.servlet.http.HttpServletResponse;
import org.bupt.bysj.auth.service.JwtService;
import org.bupt.bysj.common.exception.ErrorCode;
import org.bupt.bysj.common.response.R;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * Password hashing, stateless JWT authentication, role authorization and cookie CSRF protection.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    JwtDecoder jwtDecoder(JwtService jwt) {
        return jwt::decodeAccess;
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository(@Value("${auth.cookie-secure:true}") boolean secure) {
        var repository = new CookieCsrfTokenRepository();
        repository.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Lax").path("/api/auth"));
        return repository;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder,
                                            CsrfTokenRepository csrfRepository, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint unauthorized = (request, response, error) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            writeError(response, ErrorCode.UNAUTHORIZED, json);
        };
        AccessDeniedHandler forbidden = (request, response, error) ->
                writeError(response, error instanceof CsrfException ? ErrorCode.CSRF_INVALID : ErrorCode.FORBIDDEN, json);
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(token ->
                List.of(new SimpleGrantedAuthority("ROLE_" + token.getClaimAsString("role"))));
        var paths = PathPatternRequestMatcher.withDefaults();
        var authPaths = paths.matcher("/api/auth/**");
        var publicPaths = new OrRequestMatcher(paths.matcher("/api/auth/csrf"), paths.matcher("/api/auth/login"),
                paths.matcher("/api/auth/refresh"), paths.matcher("/api/auth/logout"));
        var bearer = new DefaultBearerTokenResolver();

        http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable()).logout(c -> c.disable())
                .csrf(c -> c.csrfTokenRepository(csrfRepository).csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // Do not clear the browser's CSRF token on every Bearer-authenticated request.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        .requireCsrfProtectionMatcher(request -> authPaths.matches(request)
                                && !Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(request.getMethod())))
                .authorizeHttpRequests(a -> a.requestMatchers(publicPaths).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/css/login.css", "/js/login.js").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/", "/index.html", "/css/login.css", "/js/login.js").permitAll()
                        .requestMatchers("/api/student/**").hasRole("STUDENT")
                        .requestMatchers("/api/teacher/**").hasRole("TEACHER")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(o -> o.bearerTokenResolver(request -> publicPaths.matches(request) ? null : bearer.resolve(request))
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden)
                        .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(converter)));
        return http.build();
    }

    private void writeError(HttpServletResponse response, ErrorCode code, ObjectMapper json) throws IOException {
        response.setStatus(code.status());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(json.writeValueAsString(R.fail(code.name(), code.message())));
    }
}
