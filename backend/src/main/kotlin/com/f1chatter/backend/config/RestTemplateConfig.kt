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
        factory.setConnectTimeout(DEFAULT_CONNECT_TIMEOUT_MS)
        factory.setReadTimeout(DEFAULT_READ_TIMEOUT_MS)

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
        factory.setConnectTimeout(IMAGE_PROXY_CONNECT_TIMEOUT_MS)
        factory.setReadTimeout(IMAGE_PROXY_READ_TIMEOUT_MS)

        return RestTemplate(factory)
    }

    private companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 10_000
        const val DEFAULT_READ_TIMEOUT_MS = 30_000

        // Tighter than the default: an image is small and the caller is waiting.
        const val IMAGE_PROXY_CONNECT_TIMEOUT_MS = 5_000
        const val IMAGE_PROXY_READ_TIMEOUT_MS = 10_000
    }
}
