package com.firefighters.core.spring;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Maps backend public/private media independently of the frontend assets served by Nginx.
 * Spring Security authorizes private requests; their responses are configured not to be stored.
 */
@Configuration(proxyBeanMethods = false)
public class WebResourcesConfiguration implements WebMvcConfigurer {
    /**
     * {@inheritDoc}
     * Maps /web/private/** with no-store caching and /web/resources/** with one-hour public caching.
     * Authorization is enforced by Spring Security rather than by these filesystem mappings.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/web/private/**")
            .addResourceLocations("classpath:/web/private/")
            .setCacheControl(CacheControl.noStore());
        registry.addResourceHandler("/web/resources/**")
            .addResourceLocations("classpath:/web/resources/")
            .setCacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic());
    }
}
