package com.stack.ecom.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * Lets browsers keep the Angular files for a year. The build puts a hash in their names,
 * so a new version has new names. index.html is not included, so updates show at once.
 */
@Configuration
public class StaticCacheConfig implements WebMvcConfigurer {

    @Value("${spring.web.resources.static-locations}")
    private String[] locations;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/*-*.js", "/*-*.css", "/media/**")
                .addResourceLocations(locations)
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
