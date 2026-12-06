package com.example.hrms.features.biometric;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
@Getter
public class PythonFaceServiceConfig {

    @Value("${app.biometric.face-service-url:}")
    private String faceServiceUrl;

    @Value("${app.biometric.face-service-api-key:}")
    private String faceServiceApiKey;

    @Value("${app.biometric.face-service-timeout-ms:5000}")
    private int faceServiceTimeoutMs;

    @Bean
    RestClient pythonFaceRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(Math.min(faceServiceTimeoutMs, 3000)));
        factory.setReadTimeout(Duration.ofMillis(faceServiceTimeoutMs));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}
