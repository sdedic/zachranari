package com.firefighters.core.spring;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class WebResourcesConfiguration implements WebMvcConfigurer {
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
