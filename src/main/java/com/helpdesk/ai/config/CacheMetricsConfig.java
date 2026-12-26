package com.helpdesk.ai.config;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.cache.Cache;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheManager;

/**
 * Publishes metrics for the ticket cache so we can see how well it works.
 *
 * <p>Metrics are available at {@code /actuator/metrics}:
 * <ul>
 *   <li>{@code helpdesk.cache.lookups} - number of cache hits and misses</li>
 *   <li>{@code helpdesk.cache.hit.rate} - hits as a percentage of all lookups</li>
 * </ul>
 *
 * <p>A <b>hit</b> means the ticket was found in Redis. A <b>miss</b> means it was
 * not found, so the database was used.
 */
@Configuration
public class CacheMetricsConfig {

    /** Metric name used for the hit and miss counters. */
    private static final String LOOKUPS_METRIC = "helpdesk.cache.lookups";

    /** Metric name used for the hit rate percentage. */
    private static final String HIT_RATE_METRIC = "helpdesk.cache.hit.rate";

    /**
     * Registers the ticket cache metrics with Micrometer.
     *
     * @param cacheManager the Redis cache manager that owns the ticket cache
     * @return a binder that Spring calls once to register the metrics
     * @throws IllegalStateException if the ticket cache is not a Redis cache
     */
    @Bean
    public MeterBinder ticketCacheMetrics(RedisCacheManager cacheManager) {
        return registry -> {
            // Get the ticket cache from the cache manager.
            Cache cache = cacheManager.getCache(CacheNames.TICKET_BY_ID);

            // The manager wraps the cache for transactions, so unwrap it to reach the real one.
            if (cache instanceof TransactionAwareCacheDecorator decorator) {
                cache = decorator.getTargetCache();
            }

            // Fail fast at startup if the cache is not a Redis cache.
            if (!(cache instanceof RedisCache redisCache)) {
                throw new IllegalStateException("Ticket Redis cache is not configured");
            }

            // Counter: how many times a ticket was found in the cache.
            FunctionCounter.builder(LOOKUPS_METRIC, redisCache, c -> c.getStatistics().getHits())
                    .tag("cache", CacheNames.TICKET_BY_ID)
                    .tag("result", "hit")
                    .register(registry);

            // Counter: how many times a ticket was not found in the cache.
            FunctionCounter.builder(LOOKUPS_METRIC, redisCache, c -> c.getStatistics().getMisses())
                    .tag("cache", CacheNames.TICKET_BY_ID)
                    .tag("result", "miss")
                    .register(registry);

            // Gauge: hit rate as a percentage, calculated each time the metric is read.
            Gauge.builder(HIT_RATE_METRIC, redisCache, CacheMetricsConfig::hitRatePercent)
                    .tag("cache", CacheNames.TICKET_BY_ID)
                    .description("Ticket cache hit rate percentage")
                    .register(registry);
        };
    }

    /**
     * Calculates the cache hit rate as a percentage.
     *
     * @param cache the Redis cache to read statistics from
     * @return a value from 0.0 to 100.0, or 0.0 if there were no lookups yet
     */
    private static double hitRatePercent(RedisCache cache) {
        var statistics = cache.getStatistics();

        long hits = statistics.getHits();
        long misses = statistics.getMisses();
        long total = hits + misses;

        // Avoid dividing by zero when the cache has not been used yet.
        return total == 0 ? 0.0 : (hits * 100.0) / total;
    }
}
