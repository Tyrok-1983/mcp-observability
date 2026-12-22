package dev.example.mcpobs.config;

import dev.example.mcpobs.core.SourcesProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Единая фабрика RestClient для real-источников: URL из properties + таймауты.
 * Connect-timeout задаётся на java.net.http.HttpClient, read-timeout — на фабрике запросов.
 * Один способ построения клиентов вместо повтора builder.baseUrl(...).build() в каждом источнике.
 */
@Component
public class RestClientFactory {

    private final RestClient.Builder builder;

    public RestClientFactory(RestClient.Builder builder) {
        this.builder = builder;
    }

    public RestClient forUrl(String url, String propertyName, Duration requestTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(requestTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(requestTimeout);
        return builder
                .baseUrl(SourcesProperties.require(url, propertyName))
                .requestFactory(requestFactory)
                .build();
    }
}
