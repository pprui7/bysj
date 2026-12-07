package org.bupt.bysj.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class RedisFailureTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean StringRedisTemplate redis;
    private String originalHash;

    @BeforeEach @SuppressWarnings("unchecked") void setup() {
        when(redis.opsForValue()).thenReturn(mock(ValueOperations.class));
        jdbc.update("delete from sys_user");
        originalHash = new BCryptPasswordEncoder().encode("Initial-password-32");
        jdbc.update("insert into sys_user(username,password_hash,real_name,role,enabled,created_at,updated_at) values(?,?,?,?,true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
                "student", originalHash, "Student", "STUDENT");
    }

    @Test void redisFailureBlocksRefreshLoginLogoutButNotAccess() throws Exception {
        var login = login();
        String access = json.readTree(login.getResponse().getContentAsString()).path("data").asText();
        Cookie refresh = login.getResponse().getCookie("refresh_token");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("offline"));
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("offline"));
        mvc.perform(csrf(post("/api/auth/refresh").cookie(refresh)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(cookie().doesNotExist("refresh_token"));
        mvc.perform(csrf(post("/api/auth/logout").cookie(refresh))).andExpect(status().isServiceUnavailable());
        var values = redis.opsForValue();
        doThrow(new RedisConnectionFailureException("offline")).when(values)
                .set(anyString(), anyString(), any(java.time.Duration.class));
        mvc.perform(csrf(post("/api/auth/login").contentType("application/json")
                .content("{\"username\":\"student\",\"password\":\"Initial-password-32\"}")))
                .andExpect(status().isServiceUnavailable()).andExpect(cookie().doesNotExist("refresh_token"));
        clearInvocations(redis);
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
        verifyNoInteractions(redis);
    }

    @Test void failedRevocationRollsBackPasswordChange() throws Exception {
        var login = login();
        String access = json.readTree(login.getResponse().getContentAsString()).path("data").asText();
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("offline"));
        mvc.perform(csrf(post("/api/auth/change-password").cookie(login.getResponse().getCookie("refresh_token"))
                .header("Authorization", "Bearer " + access).contentType("application/json")
                .content("{\"oldPassword\":\"Initial-password-32\",\"newPassword\":\"New-password-43\"}")))
                .andExpect(status().isServiceUnavailable());
        assertThat(jdbc.queryForObject("select password_hash from sys_user where username='student'", String.class)).isEqualTo(originalHash);
    }

    private MvcResult login() throws Exception {
        return mvc.perform(csrf(post("/api/auth/login").contentType("application/json")
                .content("{\"username\":\"student\",\"password\":\"Initial-password-32\"}")))
                .andExpect(status().isOk()).andReturn();
    }

    private MockHttpServletRequestBuilder csrf(MockHttpServletRequestBuilder request) throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        return request.cookie(result.getResponse().getCookie("XSRF-TOKEN"))
                .header("X-XSRF-TOKEN", json.readTree(result.getResponse().getContentAsString()).path("data").path("token").asText());
    }
}
