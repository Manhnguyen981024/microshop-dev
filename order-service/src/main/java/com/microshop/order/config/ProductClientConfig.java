package com.microshop.order.config;

import com.microshop.order.client.ProductClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Tao bean ProductClient tu interface. Tam thoi CHUA gan token (product-service chua co xac thuc).
 * Sau nay: them OAuth2ClientHttpRequestInterceptor (client_credentials) vao RestClient.
 */
@Configuration
public class ProductClientConfig {

    @Bean
    ProductClient productClient(RestClient.Builder builder,
                                @Value("${microshop.product-service-url}") String productServiceUrl) {
        // Luon dat timeout khi goi qua mang: product-service cham thi order-service khong bi treo theo.
        var httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        RestClient restClient = builder
                .baseUrl(productServiceUrl)
                .requestFactory(requestFactory)
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient)).build()
                .createClient(ProductClient.class);
    }
}
