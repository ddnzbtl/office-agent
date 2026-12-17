package com.example.officeagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.example.officeagent.config.OfficeAgentProperties;

@SpringBootApplication
@EnableConfigurationProperties(OfficeAgentProperties.class)
public class OfficeAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(OfficeAgentApplication.class, args);
    }
}
