package com.f1chatter.backend.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestTemplate
import java.net.HttpURLConnection

@Configuration
class RestTemplateConfig {

    @Bean
    @Primary
    fun restTemplate(): RestTemplate {
        val factory = SimpleClientHttpRequestFactory()

        // Set timeouts to prevent 504 Gateway Timeout errors
        factory.setConnectTimeout(10000) // 10 seconds connect timeout
        factory.setReadTimeout(30000)    // 30 seconds read timeout

        return RestTemplate(factory)
    }

    /**
     * Client for the image proxy, which fetches a URL supplied by the caller.
     *
     * Redirects are off on purpose: the host allow-list is checked against the
     * URL we are given, and a permitted host that answers with a 302 could
     * otherwise walk this request to any address the server can reach,
     * including internal and cloud-metadata endpoints.
     */
    @Bean("imageProxyRestTemplate")
    fun imageProxyRestTemplate(): RestTemplate {
        val factory = object : SimpleClientHttpRequestFactory() {
            override fun prepareConnection(connection: HttpURLConnection, httpMethod: String) {
                super.prepareConnection(connection, httpMethod)
                connection.instanceFollowRedirects = false
            }
        }
        factory.setConnectTimeout(5000)
        factory.setReadTimeout(10000)

        return RestTemplate(factory)
    }
}
