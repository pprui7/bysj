package org.bupt.auth;

import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import org.bupt.auth.auth.config.SecurityConfig;
import org.bupt.auth.auth.controller.AuthController;
import org.bupt.auth.auth.dto.LoginResponse;
import org.bupt.auth.auth.filter.JwtAuthFilter;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.BusinessException;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.exception.GlobalExceptionHandler;
import org.bupt.auth.common.response.JsonResponseWriter;
import org.bupt.auth.user.entity.Role;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(AuthResponseTests.Config.class)
@WebAppConfiguration
class AuthResponseTests {
    @TestConfiguration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({AuthController.class, SecurityConfig.class, JwtAuthFilter.class,
            GlobalExceptionHandler.class, JsonResponseWriter.class})
    static class Config {
        @Bean JwtService jwtService() { return mock(JwtService.class); }
        @Bean UserService userService() { return mock(UserService.class); }
        @Bean ObjectMapper objectMapper() { return JsonMapper.builder().build(); }
    }

    @Autowired WebApplicationContext context;
    @Autowired JwtService jwt;
    @Autowired UserService users;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper mapper;
    MockMvc mvc;
    User user;

    @BeforeEach
    void setup() {
        reset(jwt, users);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        user = new User();
        ReflectionTestUtils.setField(user, "id", 7L);
        ReflectionTestUtils.setField(user, "username", "student01");
        ReflectionTestUtils.setField(user, "realName", "测试同学");
        ReflectionTestUtils.setField(user, "role", Role.STUDENT);
        ReflectionTestUtils.setField(user, "password", passwords.encode("test-password"));
        when(users.findByUsername("student01")).thenReturn(user);
        when(users.findById(7L)).thenReturn(user);
        when(jwt.validateAccessToken("valid-access")).thenReturn(Jwt.withTokenValue("valid-access")
                .header("alg", "HS256").subject("7").claim("role", "STUDENT").build());
    }

    // Use the real public CSRF endpoint and real cookie, not a csrf() test shortcut.
    MockHttpServletRequestBuilder csrfPost(String path) throws Exception {
        var result = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        var data = mapper.readTree(result.getResponse().getContentAsString()).get("data");
        return post(path).cookie(result.getResponse().getCookie("XSRF-TOKEN"))
                .header(data.get("headerName").asText(), data.get("token").asText());
    }

    ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(csrfPost(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions refresh(String value) throws Exception {
        return mvc.perform(csrfPost("/auth/refresh").cookie(new Cookie("refresh_token", value)));
    }

    void assertError(ResultActions result, int expected) throws Exception {
        result.andExpect(status().is(expected))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(String.valueOf(expected)))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    void assertRefreshCookie(Cookie cookie, String value, int maxAge) {
        assertNotNull(cookie);
        assertEquals(value, cookie.getValue());
        assertEquals("/auth", cookie.getPath());
        assertEquals(maxAge, cookie.getMaxAge());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.getSecure());
        assertEquals("Lax", cookie.getAttribute("SameSite"));
        assertNull(cookie.getDomain());
    }

    @Test void csrfEndpointIsPublicAndDoesNotCreateHttpSession() throws Exception {
        var result = mvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.data.token").isNotEmpty()).andReturn();
        var cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.getSecure());
        assertEquals("Lax", cookie.getAttribute("SameSite"));
        assertNull(result.getRequest().getSession(false));
        assertTrue(result.getResponse().getHeader("Cache-Control").contains("no-store"));
    }

    @Test void everyAuthPostRequiresCsrf() throws Exception {
        for (String path : java.util.List.of("/auth/login", "/auth/refresh", "/auth/logout")) {
            assertError(mvc.perform(post(path).cookie(new Cookie("refresh_token", "existing"))
                    .contentType(MediaType.APPLICATION_JSON).content("{}")), 403);
        }
        verifyNoInteractions(jwt, users);
    }

    @Test void wrongCsrfHeaderRejectedEvenWithCookie() throws Exception {
        assertError(mvc.perform(csrfPost("/auth/logout").with(request -> {
            request.removeHeader("X-XSRF-TOKEN");
            request.addHeader("X-XSRF-TOKEN", "wrong");
            return request;
        })), 403);
        verifyNoInteractions(jwt);
    }

    @Test void csrfHeaderWithoutCookieRejected() throws Exception {
        var response = mvc.perform(get("/auth/csrf")).andReturn().getResponse();
        var data = mapper.readTree(response.getContentAsString()).get("data");
        assertError(mvc.perform(post("/auth/logout")
                .header(data.get("headerName").asText(), data.get("token").asText())), 403);
    }

    @Test void loginReturnsAccessAndHttpOnlyRefreshCookie() throws Exception {
        when(jwt.login(user)).thenReturn(new LoginResponse("access-one", "refresh-one"));
        var response = postJson("/auth/login", "{\"username\":\"student01\",\"password\":\"test-password\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.accessToken").value("access-one"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist()).andReturn().getResponse();
        assertRefreshCookie(response.getCookie("refresh_token"), "refresh-one", 604800);
        assertEquals(0, response.getCookie("XSRF-TOKEN").getMaxAge());
    }

    @Test void refreshReadsCookieAndRotatesItWithoutLeakingToJson() throws Exception {
        when(jwt.refresh("refresh-one")).thenReturn(new LoginResponse("access-two", "refresh-two"));
        var response = refresh("refresh-one")
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.accessToken").value("access-two"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist()).andReturn().getResponse();
        assertRefreshCookie(response.getCookie("refresh_token"), "refresh-two", 604800);
    }

    @Test void refreshRejectsLegacyBodyWithoutCookie() throws Exception {
        assertError(postJson("/auth/refresh", "{\"refreshToken\":\"body-token\"}"), 401);
        verifyNoInteractions(jwt);
    }

    @Test void refreshUsesCookieInsteadOfConflictingBody() throws Exception {
        when(jwt.refresh("cookie-token")).thenReturn(new LoginResponse("access", "new-cookie-token"));
        mvc.perform(csrfPost("/auth/refresh").cookie(new Cookie("refresh_token", "cookie-token"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"body-token\"}"))
                .andExpect(status().isOk());
        verify(jwt).refresh("cookie-token");
        verify(jwt, never()).refresh("body-token");
    }

    @Test void logoutRevokesCookieSessionAndClearsBothCookies() throws Exception {
        var response = mvc.perform(csrfPost("/auth/logout").cookie(new Cookie("refresh_token", "refresh-one")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data").value(nullValue())).andReturn().getResponse();
        verify(jwt).logout("refresh-one");
        assertRefreshCookie(response.getCookie("refresh_token"), "", 0);
        assertEquals(0, response.getCookie("XSRF-TOKEN").getMaxAge());
    }

    @Test void logoutWithoutCookieIsIdempotentButStillRequiresCsrf() throws Exception {
        var response = mvc.perform(csrfPost("/auth/logout")).andExpect(status().isOk()).andReturn().getResponse();
        assertRefreshCookie(response.getCookie("refresh_token"), "", 0);
        verifyNoInteractions(jwt);
    }

    @Test void expiredLogoutCookieCanBeCleared() throws Exception {
        doThrow(new JwtException("expired")).when(jwt).logout("expired");
        var response = mvc.perform(csrfPost("/auth/logout").cookie(new Cookie("refresh_token", "expired")))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertRefreshCookie(response.getCookie("refresh_token"), "", 0);
    }

    @Test void failedRefreshDoesNotOverwriteRotatedCookie() throws Exception {
        when(jwt.refresh("expired")).thenThrow(new JwtException("expired"));
        var result = refresh("expired");
        assertError(result, 401);
        assertNull(result.andReturn().getResponse().getCookie("refresh_token"));
    }

    @Test void backendFailurePreservesCookieForRetry() throws Exception {
        when(jwt.refresh("refresh-one")).thenThrow(new RedisConnectionFailureException("offline"));
        var result = refresh("refresh-one");
        assertError(result, 503);
        assertNull(result.andReturn().getResponse().getCookie("refresh_token"));
        doThrow(new RedisConnectionFailureException("offline")).when(jwt).logout("refresh-one");
        var logout = mvc.perform(csrfPost("/auth/logout").cookie(new Cookie("refresh_token", "refresh-one")));
        assertError(logout, 503);
        assertNull(logout.andReturn().getResponse().getCookie("refresh_token"));
    }

    @Test void infoWrapsUserAndOmitsPasswordHash() throws Exception {
        mvc.perform(get("/auth/info").header("Authorization", "Bearer valid-access"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.username").value("student01"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test void missingAuthorizationReturnsR() throws Exception {
        assertError(mvc.perform(get("/auth/info")), 401);
    }

    @Test void expiredAccessReturnsRFromFilter() throws Exception {
        when(jwt.validateAccessToken("expired")).thenThrow(new JwtException("internal token details"));
        assertError(mvc.perform(get("/auth/info").header("Authorization", "Bearer expired")), 401);
    }

    @Test void redisFailureReturnsRFromFilter() throws Exception {
        when(jwt.validateAccessToken("valid-access")).thenThrow(new RedisConnectionFailureException("offline"));
        assertError(mvc.perform(get("/auth/info").header("Authorization", "Bearer valid-access")), 503);
    }

    @Test void wrongPasswordReturnsRWith401() throws Exception {
        assertError(postJson("/auth/login", "{\"username\":\"student01\",\"password\":\"wrong\"}"), 401);
    }

    @Test void unknownUserReturnsRWith401() throws Exception {
        when(users.findByUsername("unknown")).thenThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));
        assertError(postJson("/auth/login", "{\"username\":\"unknown\",\"password\":\"wrong\"}"), 401);
    }

    @Test void emptyCredentialsReturnRWith400() throws Exception {
        assertError(postJson("/auth/login", "{\"username\":\" \",\"password\":\"\"}"), 400);
    }

    @Test void missingRefreshCookieReturnsRWith401() throws Exception {
        assertError(mvc.perform(csrfPost("/auth/refresh")), 401);
    }

    @Test void malformedJsonReturnsRWith400() throws Exception {
        assertError(postJson("/auth/login", "{"), 400);
    }

    @Test void deniedOperationReturnsRWith403() throws Exception {
        when(users.findById(7L)).thenThrow(new org.springframework.security.access.AccessDeniedException("denied"));
        assertError(mvc.perform(get("/auth/info").header("Authorization", "Bearer valid-access")), 403);
    }

    @Test void unexpectedFailureReturnsRWithoutInternalDetails() throws Exception {
        when(users.findById(7L)).thenThrow(new IllegalStateException("sensitive internal detail"));
        assertError(mvc.perform(get("/auth/info").header("Authorization", "Bearer valid-access")), 500);
    }

    @Test void unsupportedMethodReturnsRWith405() throws Exception {
        assertError(mvc.perform(get("/auth/login")), 405);
    }
}
