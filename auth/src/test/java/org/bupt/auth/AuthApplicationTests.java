package org.bupt.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.entity.Role;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AuthApplicationTests {
    @Autowired JwtService jwtService;
    @MockitoBean StringRedisTemplate redis;
    @Autowired org.springframework.web.context.WebApplicationContext context;

    @Test
    void contextLoads() {
    }

    @Test
    void loginPageAndAssetsArePublic() throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
        for (String path : java.util.List.of("/", "/index.html", "/css/login.css", "/js/login.js")) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void loginIssuesUsableSignedTokens() {
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        when(redis.hasKey(anyString())).thenReturn(true);
        User user = new User();
        ReflectionTestUtils.setField(user, "id", 7L);
        ReflectionTestUtils.setField(user, "username", "student01");
        ReflectionTestUtils.setField(user, "realName", "测试同学");
        ReflectionTestUtils.setField(user, "role", Role.STUDENT);
        var tokens = jwtService.login(user);
        assertEquals("7", jwtService.validateAccessToken(tokens.accessToken()).getSubject());
        assertNotNull(tokens.refreshToken());
        assertNotEquals(tokens.accessToken(), tokens.refreshToken());
    }

}
