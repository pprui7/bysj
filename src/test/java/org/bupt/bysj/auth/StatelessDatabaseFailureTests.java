package org.bupt.bysj.auth;

import org.bupt.bysj.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class StatelessDatabaseFailureTests extends RedisTestSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    @MockitoBean UserRepository users;

    @Test void authenticationAndRefreshWorkWithoutAnyRepositoryInteraction() throws Exception {
        // Sign a realistic fixture independently; the backing user record need not exist.
        String secret = "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXphYmNkZWY=";
        var encoder = new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableSecret<>(
                new javax.crypto.spec.SecretKeySpec(java.util.Base64.getDecoder().decode(secret), "HmacSHA256")));
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder().issuer("bysj").audience(java.util.List.of("bysj-web"))
                .subject("1").issuedAt(java.time.Instant.now()).expiresAt(java.time.Instant.now().plusSeconds(900))
                .id(java.util.UUID.randomUUID().toString()).claim("username", "student").claim("realName", "Student")
                .claim("role", "STUDENT").claim("token_use", "refresh").claim("sid", java.util.UUID.randomUUID().toString()).build();
        redis.opsForValue().set("bysj:auth:refresh:" + claims.getClaim("sid"), claims.getId(), java.time.Duration.ofMinutes(15));
        String refresh = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), claims)).getTokenValue();
        when(users.findById(anyLong())).thenThrow(new DataAccessResourceFailureException("database-offline"));
        when(users.findByUsername(anyString())).thenThrow(new DataAccessResourceFailureException("database-offline"));
        var csrf = mvc.perform(get("/api/auth/csrf")).andReturn();
        Cookie csrfCookie = csrf.getResponse().getCookie("XSRF-TOKEN");
        String csrfToken = json.readTree(csrf.getResponse().getContentAsString()).path("data").path("token").asText();
        var result = mvc.perform(post("/api/auth/refresh").cookie(csrfCookie, new Cookie("refresh_token", refresh))
                .header("X-XSRF-TOKEN", csrfToken)).andExpect(status().isOk()).andReturn();
        String access = json.readTree(result.getResponse().getContentAsString()).path("data").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("student"));
        verifyNoInteractions(users);
        mvc.perform(post("/api/auth/login").cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken)
                .contentType("application/json").content("{\"username\":\"student\",\"password\":\"test-password\"}"))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }
}
