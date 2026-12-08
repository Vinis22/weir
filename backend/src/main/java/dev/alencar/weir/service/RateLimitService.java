package dev.alencar.weir.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final DefaultRedisScript<List> tokenBucketScript;

    private static final String LUA_SCRIPT = """
        local key = KEYS[1]
        local capacity = tonumber(ARGV[1])
        local refill_rate = tonumber(ARGV[2])
        local now = tonumber(ARGV[3])
        local data = redis.call('HMGET', key, 'tokens', 'last_refill')
        local tokens = tonumber(data[1])
        local last_refill = tonumber(data[2])
        if tokens == nil then
            tokens = capacity
            last_refill = now
        else
            local elapsed = math.max(0, now - last_refill)
            tokens = math.min(capacity, tokens + elapsed * refill_rate)
            last_refill = now
        end
        local allowed = 0
        if tokens >= 1 then
            tokens = tokens - 1
            allowed = 1
        end
        redis.call('HMSET', key, 'tokens', tokens, 'last_refill', last_refill)
        redis.call('EXPIRE', key, 60)
        return {allowed, math.floor(tokens)}
        """;

    public RateLimitService(StringRedisTemplate redisTemplate, JdbcTemplate jdbcTemplate) {
        this.redisTemplate = redisTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.tokenBucketScript = new DefaultRedisScript<>();
        this.tokenBucketScript.setScriptText(LUA_SCRIPT);
        this.tokenBucketScript.setResultType(List.class);
    }

    public Map<String, Object> allowRequest(String tenantId) {
        String tenant = (tenantId == null || tenantId.isBlank()) ? "acme" : tenantId;
        String nowSec = String.valueOf(System.currentTimeMillis() / 1000.0);
        List res = redisTemplate.execute(tokenBucketScript, List.of("rate:" + tenant), "20", "5", nowSec);

        boolean allowed = res != null && !res.isEmpty() && ((Number) res.get(0)).intValue() == 1;
        int remaining = (res != null && res.size() > 1) ? ((Number) res.get(1)).intValue() : 0;
        int statusCode = allowed ? 200 : 429;

        jdbcTemplate.update(
            "INSERT INTO rate_limit_events (tenant_id, status_code, remaining_tokens) VALUES (?, ?, ?)",
            tenant, statusCode, remaining
        );

        return Map.of("allowed", allowed, "statusCode", statusCode, "remainingTokens", remaining, "tenantId", tenant);
    }

    public Map<String, Object> burst(String tenantId, int count) {
        int allowedCount = 0;
        int blockedCount = 0;
        int remaining = 0;
        for (int i = 0; i < count; i++) {
            Map<String, Object> r = allowRequest(tenantId);
            if ((Boolean) r.get("allowed")) allowedCount++;
            else blockedCount++;
            remaining = ((Number) r.get("remainingTokens")).intValue();
        }
        return Map.of("total", count, "allowedCount", allowedCount, "blockedCount", blockedCount, "remainingTokens", remaining);
    }

    public Map<String, Object> getMetrics() {
        Map<String, Object> agg = jdbcTemplate.queryForMap(
            "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN status_code = 200 THEN 1 ELSE 0 END),0) AS ok_cnt, COALESCE(SUM(CASE WHEN status_code = 429 THEN 1 ELSE 0 END),0) AS blk_cnt FROM rate_limit_events"
        );
        List<Map<String, Object>> recent = jdbcTemplate.queryForList(
            "SELECT id, tenant_id AS \"tenantId\", status_code AS \"statusCode\", remaining_tokens AS \"remainingTokens\", created_at AS \"createdAt\" FROM rate_limit_events ORDER BY id DESC LIMIT 30"
        );
        return Map.of(
            "totalRequests", ((Number) agg.get("total")).longValue(),
            "allowedTotal", ((Number) agg.get("ok_cnt")).longValue(),
            "blockedTotal", ((Number) agg.get("blk_cnt")).longValue(),
            "recentEvents", recent
        );
    }
}
