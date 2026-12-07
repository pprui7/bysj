
package org.bupt.auth.auth.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.util.Base64;

@Configuration
public class JwtConfig {

    @Value("${auth.jwt.secret}")
    private String secret;

    @Value("${auth.jwt.issuer}")
    private String issuer;

    @Value("${auth.jwt.audience}")
    private String audience;

    /**
     * 创建 HS256 签名密钥
     */
    @Bean
    public SecretKey jwtSecretKey() {

        byte[] key = Base64.getDecoder().decode(secret);

        if (key.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret 至少需要 32 字节"
            );
        }

        return new SecretKeySpec(key, "HmacSHA256");
    }

    /**
     * 创建 JWT 编码器
     */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {

        JWK jwk = new OctetSequenceKey.Builder(jwtSecretKey)
                .keyID("jwt-key")
                .algorithm(JWSAlgorithm.HS256)
                .keyUse(KeyUse.SIGNATURE)
                .build();

        JWKSource<SecurityContext> jwkSource =
                new ImmutableJWKSet<>(new JWKSet(jwk));

        return new NimbusJwtEncoder(jwkSource);
    }

    /**
     * Access Token 解码器
     */
    @Bean
    public JwtDecoder accessDecoder(SecretKey jwtSecretKey) {
        return createDecoder(jwtSecretKey, "access");
    }

    /**
     * Refresh Token 解码器
     */
    @Bean
    public JwtDecoder refreshDecoder(SecretKey jwtSecretKey) {
        return createDecoder(jwtSecretKey, "refresh");
    }

    /**
     * 创建 JWT 解码器
     */
    private JwtDecoder createDecoder(
            SecretKey key,
            String tokenType) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        OAuth2TokenValidator<Jwt> validator =
                new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(issuer),
                        audienceValidator(),
                        tokenTypeValidator(tokenType)
                );

        decoder.setJwtValidator(validator);

        return decoder;
    }

    /**
     * 校验 audience
     */
    private OAuth2TokenValidator<Jwt> audienceValidator() {

        return jwt -> {

            if (jwt.getAudience() != null
                    && jwt.getAudience().contains(audience)) {

                return OAuth2TokenValidatorResult.success();
            }

            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token",
                            "Audience 不正确",
                            null
                    )
            );
        };
    }

    /**
     * 校验 Token 类型
     */
    private OAuth2TokenValidator<Jwt> tokenTypeValidator(
            String expectedType) {

        return jwt -> {

            String actualType =
                    jwt.getClaimAsString("token_use");

            if (expectedType.equals(actualType)) {
                return OAuth2TokenValidatorResult.success();
            }

            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token",
                            "Token 类型错误",
                            null
                    )
            );
        };
    }
}
