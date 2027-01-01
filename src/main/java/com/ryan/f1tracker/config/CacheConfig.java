package com.ryan.f1tracker.config;

import java.time.Duration;
import java.util.List;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(
            build("standings", Duration.ofMinutes(30)),
            build("races", Duration.ofHours(24)),
            build("drivers", Duration.ofHours(24)),
            build("lastResult", Duration.ofMinutes(30)),
            build("teams", Duration.ofMinutes(30)),
            build("seasonProgress", Duration.ofMinutes(30)),
            build("teamProgress", Duration.ofMinutes(30))));
        return manager;
    }

    private CaffeineCache build(String name, Duration ttl) {
        return new CaffeineCache(name,
            Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(100)
                .build());
    }
}
