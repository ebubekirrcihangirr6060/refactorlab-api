package com.refactorlab.api;

import com.refactorlab.api.config.RefactorLabProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(RefactorLabProperties.class)
public class RefactorlabApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(RefactorlabApiApplication.class, args);
	}

}
