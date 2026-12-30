# How logout blocks JWT reuse

Each login creates a JWT with a unique token ID (`jti`). Redis keeps a list of revoked IDs so the application can reject a token even before it expires.

Suppose you log in at 10:00 AM and receive a token with ID `ABC-123` that expires at 11:00 AM.

| Time | What happens |
| --- | --- |
| 10:00 AM | Login creates the token. There is no Redis entry for this ID yet. |
| 10:10 AM | You log out. `revoke()` stores the key `helpdesk:revoked_token:ABC-123` with value `"1"` and a time to live (TTL) of 50 minutes, the token's remaining lifetime. |
| 10:15 AM | Someone sends the same JWT again. `isRevoked()` finds the key, so the filter skips authentication with this token. |
| 11:00 AM | Redis automatically expires the key. JWT validation now rejects the token because it has expired. |

## How the check works

In `TokenBlacklistService`, both methods use the same Redis key. The value `"1"` is just a marker.

```java
// revoke() writes the marker on logout.
redisTemplate.opsForValue().set(KEY_PREFIX + jti, "1", ttl);

// isRevoked() checks whether the marker exists.
return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
```

After validating the JWT, `JwtAuthenticationFilter` keeps the claims only when `isRevoked()` returns `false`.

```java
.filter(claims -> !tokenBlacklistService.isRevoked(claims.jti()))
```

Logging out revokes only that token. A separate login has its own ID and remains active.

**If Redis is unavailable**, the current code logs a warning and lets authentication proceed. If writing or reading the marker fails, an otherwise valid token may still work after logout.
