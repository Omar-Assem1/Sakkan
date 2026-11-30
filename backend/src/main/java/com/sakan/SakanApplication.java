package com.sakan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SakanApplication {

	public static void main(String[] args) {
		SpringApplication.run(SakanApplication.class, args);
	}

}
