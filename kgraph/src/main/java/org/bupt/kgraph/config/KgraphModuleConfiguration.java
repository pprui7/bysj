package org.bupt.kgraph.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@Configuration(proxyBeanMethods = false)
@ComponentScan("org.bupt.kgraph")
@MapperScan("org.bupt.kgraph.mapper")
@EnableMethodSecurity
public class KgraphModuleConfiguration {
}
