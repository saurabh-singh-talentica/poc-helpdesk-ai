package com.helpdesk.ai.config;

import com.helpdesk.ai.dto.response.TicketResponse;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Configuration
// Turn on caching; run the cache step before the transaction step.
@EnableCaching(order = Ordered.HIGHEST_PRECEDENCE + 10)
public class RedisCacheConfig {

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory, ObjectMapper objectMapper) {

        // Save a TicketResponse in Redis as JSON text.
        JacksonJsonRedisSerializer<TicketResponse> serializer = new JacksonJsonRedisSerializer<>(
                objectMapper,
                TicketResponse.class
        );

        RedisCacheConfiguration configuration = RedisCacheConfiguration.defaultCacheConfig()
                // Keep each entry for 120 to 150 seconds; the random part stops all entries expiring together.
                .entryTtl((key, value) ->
                        Duration.ofSeconds(
                                120 + ThreadLocalRandom
                                        .current()
                                        .nextInt(31)
                        )
                )
                // Never save null values in the cache.
                .disableCachingNullValues()
                // Start every Redis key with "helpdesk:" so our keys are easy to find.
                .prefixCacheNameWith("helpdesk:")
                // Keys are stored as plain text.
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                // Values are stored as JSON.
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(serializer)
                );

        return RedisCacheManager.builder(connectionFactory)
                // Set up the ticket cache with the settings above.
                .withInitialCacheConfigurations(Map.of(
                                CacheNames.TICKET_BY_ID,
                                configuration
                        )
                )
                // Do not allow any cache name that is not listed here.
                .disableCreateOnMissingCache()
                // Write to the cache only after the database transaction commits.
                .transactionAware()
                // Count cache hits and misses for metrics.
                .enableStatistics()
                .build();
    }
}
