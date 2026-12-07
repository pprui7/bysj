package org.bupt.bysj.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthIntegrationTests.Probes.class)
class AuthIntegrationTests extends RedisTestSupport {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    @Value("${auth.jwt.secret}") String secret;
    private static final String PASSWORD = "Initial-password-32";

    @RestController
    static class Probes {
        @GetMapping("/api/teacher/probe") String teacher() { return "teacher"; }
        @GetMapping("/api/student/probe") String student() { return "student"; }
    }

    @BeforeEach void accounts() {
        jdbc.update("delete from sys_user");
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        for (String role : List.of("STUDENT", "TEACHER")) {
            jdbc.update("insert into sys_user(username,password_hash,real_name,role,enabled,created_at,updated_at) values(?,?,?,?,true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
                    role.toLowerCase(), hash, "测试用户", role);
        }
    }

    @Test void loginPageIsPublicButUserInfoAndOtherResourcesStayProtected() throws Exception {
        for (String path : List.of("/", "/index.html", "/css/login.css", "/js/login.js")) {
            mvc.perform(get(path)).andExpect(status().isOk());
            mvc.perform(head(path)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/private.txt")).andExpect(status().isUnauthorized());
        mvc.perform(post("/index.html")).andExpect(status().isUnauthorized());
    }

    @Test void loginReturnsStringAndRefreshJwtCookieWithoutServerSession() throws Exception {
        var result = login("student", PASSWORD);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("passwordHash", PASSWORD);
        Cookie refresh = result.getResponse().getCookie("refresh_token");
        assertThat(refresh.isHttpOnly()).isTrue();
        assertThat(refresh.getPath()).isEqualTo("/api/auth");
        assertThat(refresh.getMaxAge()).isEqualTo(7 * 24 * 3600);
        assertThat(refresh.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(payload(refresh.getValue()).path("token_use").asText()).isEqualTo("refresh");
        assertThat(payload(access(result)).path("token_use").asText()).isEqualTo("access");
        assertThat(payload(access(result)).has("sid")).isFalse();
        assertThat(result.getRequest().getSession(false)).isNull();
        assertThat(result.getResponse().getCookie("JSESSIONID")).isNull();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access(result)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("STUDENT"));
    }

    @Test void rolesComeFromSignedClaimsAndEnforceStudentTeacherBoundary() throws Exception {
        String student = access(login("student", PASSWORD));
        mvc.perform(get("/api/teacher/probe").header("Authorization", "Bearer " + student))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/student/probe").header("Authorization", "Bearer " + student)).andExpect(status().isOk());
        mvc.perform(get("/api/teacher/probe").header("Authorization", "Bearer " + access(login("teacher", PASSWORD))))
                .andExpect(status().isOk());
    }

    @Test void tokenAuthenticationAndRefreshDoNotDependOnUserRecord() throws Exception {
        var login = login("teacher", PASSWORD);
        jdbc.update("update sys_user set role='STUDENT', enabled=false where username='teacher'");
        mvc.perform(get("/api/teacher/probe").header("Authorization", "Bearer " + access(login))).andExpect(status().isOk());
        jdbc.update("delete from sys_user");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access(login)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("TEACHER"));
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(login.getResponse().getCookie("refresh_token")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isString());
    }

    @Test void wrongPasswordAndDisabledUserCannotLogin() throws Exception {
        postJson("/api/auth/login", Map.of("username", "student", "password", "wrong"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        jdbc.update("update sys_user set enabled=false where username='student'");
        postJson("/api/auth/login", Map.of("username", "student", "password", PASSWORD)).andExpect(status().isUnauthorized());
    }

    @Test void refreshRotatesAndRejectsReplayWithoutClearingTheNewCookie() throws Exception {
        Cookie refresh = login("student", PASSWORD).getResponse().getCookie("refresh_token");
        for (int i = 0; i < 2; i++) {
            var response = mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(refresh))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data").isString())
                    .andExpect(cookie().maxAge("refresh_token", 604800)).andReturn();
            Cookie fresh = response.getResponse().getCookie("refresh_token");
            assertThat(fresh.getValue()).isNotEqualTo(refresh.getValue());
            mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(refresh))
                    .andExpect(status().isUnauthorized()).andExpect(cookie().doesNotExist("refresh_token"));
            refresh = fresh;
            mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access(response))).andExpect(status().isOk());
        }
    }

    @Test void accessAndRefreshCannotBeUsedInterchangeably() throws Exception {
        var login = login("student", PASSWORD);
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + login.getResponse().getCookie("refresh_token").getValue()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", access(login))))
                .andExpect(status().isUnauthorized()).andExpect(cookie().doesNotExist("refresh_token"));
    }

    @Test void refreshExtendsBothJwtExpiryAndRedisTtlFromNow() throws Exception {
        Instant deadline = Instant.now().plusSeconds(90).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String refresh = signed("refresh", claims -> claims.expiresAt(deadline));
        String key = registerRefresh(refresh, java.time.Duration.ofSeconds(90));
        long before = Instant.now().getEpochSecond();
        var result = mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", refresh)))
                .andExpect(status().isOk()).andReturn();
        var fresh = payload(result.getResponse().getCookie("refresh_token").getValue());
        assertThat(fresh.path("exp").asLong()).isBetween(before + 604800, Instant.now().getEpochSecond() + 604800);
        assertThat(fresh.path("sid").asText()).isEqualTo(payload(refresh).path("sid").asText());
        assertThat(payload(access(result)).path("exp").asLong()).isBetween(before + 900, Instant.now().getEpochSecond() + 900);
        assertThat(redis.opsForValue().get(key)).isEqualTo(fresh.path("jti").asText());
        assertThat(redis.getExpire(key)).isBetween(604795L, 604800L);
    }

    @Test void logoutRevokesRefreshButAccessRemainsStateless() throws Exception {
        var login = login("student", PASSWORD);
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/logout").with(csrf()).cookie(login.getResponse().getCookie("refresh_token")))
                    .andExpect(status().isOk()).andExpect(cookie().maxAge("refresh_token", 0)).andExpect(cookie().maxAge("XSRF-TOKEN", 0));
        }
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access(login))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(login.getResponse().getCookie("refresh_token"))).andExpect(status().isUnauthorized());
    }

    @Test void passwordChangeUpdatesHashAndRevokesCurrentRefresh() throws Exception {
        var login = login("student", PASSWORD);
        mvc.perform(post("/api/auth/change-password").with(csrf()).header("Authorization", "Bearer " + access(login))
                .contentType("application/json").content(json.writeValueAsString(Map.of("oldPassword", "wrong", "newPassword", "New-password-43"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/change-password").with(csrf()).header("Authorization", "Bearer " + access(login))
                .cookie(login.getResponse().getCookie("refresh_token"))
                .contentType("application/json").content(json.writeValueAsString(Map.of("oldPassword", PASSWORD, "newPassword", "New-password-43"))))
                .andExpect(status().isOk()).andExpect(cookie().maxAge("refresh_token", 0));
        postJson("/api/auth/login", Map.of("username", "student", "password", PASSWORD)).andExpect(status().isUnauthorized());
        login("student", "New-password-43");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access(login))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(login.getResponse().getCookie("refresh_token"))).andExpect(status().isUnauthorized());
    }

    @Test void invalidClaimsAreRejectedForBothTokenPurposes() throws Exception {
        List<Consumer<JwtClaimsSet.Builder>> broken = List.of(
                c -> c.issuer("wrong"), c -> c.audience(List.of("wrong")), c -> c.subject("not-a-number"),
                c -> c.claim("role", "ADMIN"), c -> c.claim("token_use", "other"), c -> c.claim("username", ""),
                c -> c.expiresAt(Instant.now().minusSeconds(1)), c -> c.issuedAt(Instant.now().plusSeconds(120)),
                c -> c.claims(map -> map.remove("exp")), c -> c.claims(map -> map.remove("role")),
                c -> c.claims(map -> map.remove("iat")), c -> c.claims(map -> map.remove("jti")));
        for (var change : broken) {
            mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + signed("access", change)))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
            mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", signed("refresh", change))))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test void missingMalformedTamperedAndUnsignedTokensFail() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").with(csrf())).andExpect(status().isUnauthorized());
        String[] parts = signed("access", c -> {}).split("\\.");
        String badSignature = (parts[2].charAt(0) == 'A' ? "B" : "A") + parts[2].substring(1);
        String noneHeader = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (String raw : List.of("bad.jwt.token", parts[0] + "." + parts[1] + "." + badSignature, noneHeader + "." + parts[1] + ".")) {
            mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + raw)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", raw))).andExpect(status().isUnauthorized());
        }
    }

    @Test void csrfIsRequiredEvenForEncodedPathsAndRemainsStableForBearerRequests() throws Exception {
        mvc.perform(post("/api/auth/refresh")).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post(java.net.URI.create("/api/%61uth/login")).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        var login = login("student", PASSWORD);
        var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie cookie = csrf.getResponse().getCookie("XSRF-TOKEN");
        String token = json.readTree(csrf.getResponse().getContentAsString()).path("data").path("token").asText();
        mvc.perform(get("/api/auth/me").cookie(cookie).header("Authorization", "Bearer " + access(login)))
                .andExpect(status().isOk()).andExpect(cookie().doesNotExist("XSRF-TOKEN"));
        mvc.perform(post("/api/auth/refresh").cookie(cookie, login.getResponse().getCookie("refresh_token"))
                .header("X-XSRF-TOKEN", token)).andExpect(status().isOk());
    }

    @Test void staleAuthorizationDoesNotBlockRefreshOrLogout() throws Exception {
        Cookie refresh = login("student", PASSWORD).getResponse().getCookie("refresh_token");
        for (String path : List.of("/api/auth/refresh", "/api/auth/logout")) {
            mvc.perform(post(path).with(csrf()).cookie(refresh).header("Authorization", "Bearer invalid.expired.token"))
                    .andExpect(status().isOk());
        }
    }

    @Test void invalidParametersAndUtf8PasswordLengthReturnR() throws Exception {
        postJson("/api/auth/login", Map.of("username", "", "password", "")).andExpect(status().isBadRequest());
        postJson("/api/auth/login", Map.of("username", "student", "password", PASSWORD, "role", "TEACHER")).andExpect(status().isBadRequest());
        postJson("/api/auth/login", Map.of("username", "student", "password", "密".repeat(30))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(post("/api/auth/change-password").with(csrf()).header("Authorization", "Bearer " + access(login("student", PASSWORD)))
                .contentType("application/json").content(json.writeValueAsString(Map.of("oldPassword", PASSWORD, "newPassword", "密".repeat(30)))))
                .andExpect(status().isBadRequest());
    }

    private ResultActions postJson(String path, Object body) throws Exception {
        return mvc.perform(post(path).with(csrf()).contentType("application/json").content(json.writeValueAsString(body)));
    }
    private MvcResult login(String username, String password) throws Exception {
        return postJson("/api/auth/login", Map.of("username", username, "password", password))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isString()).andReturn();
    }
    private String access(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("data").asText();
    }
    private tools.jackson.databind.JsonNode payload(String token) {
        return json.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
    }
    private RequestPostProcessor csrf() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        String token = json.readTree(result.getResponse().getContentAsString()).path("data").path("token").asText();
        assertThat(cookie).isNotNull();
        return request -> {
            var cookies = new ArrayList<Cookie>();
            if (request.getCookies() != null) cookies.addAll(Arrays.asList(request.getCookies()));
            cookies.add(cookie);
            request.setCookies(cookies.toArray(Cookie[]::new));
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }
    private String signed(String type, Consumer<JwtClaimsSet.Builder> change) {
        var claims = JwtClaimsSet.builder().issuer("bysj").audience(List.of("bysj-web")).subject("1")
                .issuedAt(Instant.now().minusSeconds(60)).expiresAt(Instant.now().plusSeconds(900))
                .id(UUID.randomUUID().toString()).claim("username", "student").claim("realName", "Student")
                .claim("role", "STUDENT").claim("token_use", type);
        if ("refresh".equals(type)) claims.claim("sid", UUID.randomUUID().toString());
        change.accept(claims);
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(Base64.getDecoder().decode(secret), "HmacSHA256")));
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
    }

    private String registerRefresh(String token, java.time.Duration ttl) {
        var claims = payload(token);
        String key = "bysj:auth:refresh:" + claims.path("sid").asText();
        redis.opsForValue().set(key, claims.path("jti").asText(), ttl);
        return key;
    }

    @Test void concurrentRefreshOnlyOneWinsAndWinnerCanRefreshAgain() throws Exception {
        Cookie old = login("student", PASSWORD).getResponse().getCookie("refresh_token");
        var csrf = csrf();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var futures = new ArrayList<java.util.concurrent.Future<MvcResult>>();
            for (int i = 0; i < 8; i++) futures.add(pool.submit(() -> {
                start.await();
                return mvc.perform(post("/api/auth/refresh").with(csrf).cookie(old)).andReturn();
            }));
            start.countDown();
            var results = new ArrayList<MvcResult>();
            for (var future : futures) results.add(future.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 200)).hasSize(1);
            assertThat(results.stream().filter(r -> r.getResponse().getStatus() == 401)).hasSize(7);
            for (var result : results) {
                if (result.getResponse().getStatus() == 401) assertThat(result.getResponse().getCookie("refresh_token")).isNull();
                else mvc.perform(post("/api/auth/refresh").with(csrf).cookie(result.getResponse().getCookie("refresh_token")))
                        .andExpect(status().isOk());
            }
        }
    }

    @Test void missingRedisStateExpiredJwtAndMissingSessionIdCannotRefresh() throws Exception {
        String valid = signed("refresh", c -> {});
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", valid)))
                .andExpect(status().isUnauthorized());
        String expired = signed("refresh", c -> c.expiresAt(Instant.now().minusSeconds(1)));
        registerRefresh(expired, java.time.Duration.ofMinutes(1));
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", expired)))
                .andExpect(status().isUnauthorized());
        String noSid = signed("refresh", c -> c.claims(map -> map.remove("sid")));
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", noSid)))
                .andExpect(status().isUnauthorized());
    }

    @Test void logoutUsingOldTokenRevokesRotatedLoginButNotOtherLogin() throws Exception {
        Cookie first = login("student", PASSWORD).getResponse().getCookie("refresh_token");
        Cookie second = login("student", PASSWORD).getResponse().getCookie("refresh_token");
        var rotated = mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(first)).andExpect(status().isOk()).andReturn();
        mvc.perform(post("/api/auth/logout").with(csrf()).cookie(first)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(rotated.getResponse().getCookie("refresh_token")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(second)).andExpect(status().isOk());
    }
}
