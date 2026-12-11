package org.bupt.auth;

import org.bupt.practice.config.PracticeModuleConfiguration;
import org.bupt.kgraph.config.KgraphModuleConfiguration;
import org.bupt.common.exception.GlobalExceptionHandler;
import org.bupt.common.response.JsonResponseWriter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({PracticeModuleConfiguration.class, KgraphModuleConfiguration.class,
        GlobalExceptionHandler.class, JsonResponseWriter.class})
public class AuthApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthApplication.class, args);
    }

}
