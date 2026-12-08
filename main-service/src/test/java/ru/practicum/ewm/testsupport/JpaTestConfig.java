package ru.practicum.ewm.testsupport;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan(basePackages = "ru.practicum.ewm")
@EnableJpaRepositories(basePackages = "ru.practicum.ewm")
public class JpaTestConfig {
}
