package com.f1chatter.backend.config

import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/**
 * CORS lives in SecurityConfig only. This class used to declare a second,
 * slightly different allow-list via addCorsMappings, so the two could drift
 * and it was ambiguous which one applied.
 */
@Configuration
class WebConfig : WebMvcConfigurer {
    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        registry.addResourceHandler("/**")
            .addResourceLocations("classpath:/public/")
    }
}
