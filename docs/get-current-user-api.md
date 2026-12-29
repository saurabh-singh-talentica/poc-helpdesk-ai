# Get the current user

`GET /api/v1/auth/me` returns the account associated with the bearer token on the request. **The JWT identifies the caller. The database supplies the current account details.**

For example, if Arya sends her token, the endpoint returns Arya's account. Rahul can call the same URL with his own token and receive his account. Neither caller supplies an email, user ID, password, or request body.

```http
GET /api/v1/auth/me HTTP/1.1
Authorization: Bearer <access-token>
```

## Follow one request

The key to understanding `/me` is that the same email travels through several objects. Here is where to look for it when stepping through Arya's request in a debugger.

| Stage | Expression | Example value |
| --- | --- | --- |
| JWT payload | `sub` | `arya@example.com` |
| Validated token | `claims.email()` | `arya@example.com` |
| Spring Security | `authentication.getPrincipal()` | `arya@example.com` |
| Controller | `authentication.getName()` | `arya@example.com` |
| Service | `getCurrentUser(email)` | `email = "arya@example.com"` |

### From login to the response

The [full flow diagram](images/get-current-user-flow.png) starts at login. Follow the right branch at both decision points for a successful request.

![Login issues a JWT. The client sends it to /me. Authentication failure returns 401, a missing account returns 404, and a matching account returns 200.](images/get-current-user-flow.png)

```

## 1. Login creates a token that identifies Arya

Arya first signs in with her email and password. After authentication succeeds, [AuthServiceImpl.buildAuthResponse()](../src/main/java/com/helpdesk/ai/service/impl/AuthServiceImpl.java) calls `jwtService.generateAccessToken(user)`. The client keeps the returned access token for later requests.

When [JwtService](../src/main/java/com/helpdesk/ai/security/JwtService.java) issues an access token, it stores the account email in the JWT subject claim, named `sub`.

```java
payload.put("sub", user.getEmail());
```

Each named value in a JWT is called a **claim**. These claims explain how the application distinguishes an account from an individual login.

| Claim | Meaning in this application |
| --- | --- |
| `sub` | The account email used to look up the caller |
| `uid` | The account UUID. The current implementation looks up the account by email. |
| `role` | The role at the time the token was issued |
| `iss` | The issuer the application expects |
| `iat` and `exp` | When the token was issued and when it expires |
| `jti` | The ID of this specific token, used to check revocation |

## 2. The client sends the token with each request

In Postman, select **GET**, enter `http://localhost:8080/api/v1/auth/me`, and choose **Authorization → Bearer Token**. Paste only the access token into the token field. Postman adds the `Bearer ` prefix to the header shown above. Leave the request body empty.

The application uses stateless sessions. A successful login in one Postman request does not automatically authenticate the next request. The header is what connects the two.

## 3. The JWT filter decides whether to establish an identity

[JwtAuthenticationFilter](../src/main/java/com/helpdesk/ai/security/JwtAuthenticationFilter.java) runs before the controller. For a request without an existing authentication, it performs three checks.

1. **Extract the token.** Read the `Authorization` header and remove the `Bearer ` prefix.
2. **Validate the token.** `JwtService.parseAndValidate()` checks the token structure, signature, issuer, expiration, and required claims. The signature check lets the application detect changes to the email or role after issuance.
3. **Check revocation.** [TokenBlacklistService](../src/main/java/com/helpdesk/ai/security/TokenBlacklistService.java) looks for the token's `jti` in Redis. This lets logout invalidate one token before its expiration. The Redis entry expires when the token does.

If the token is missing, invalid, expired, or recorded as revoked, the filter continues without establishing an authenticated user. [SecurityConfig](../src/main/java/com/helpdesk/ai/config/SecurityConfig.java) requires authentication for `/me`, so Spring Security returns **401** before the controller runs.

**Redis availability matters.** If the Redis lookup throws an exception, the current implementation logs a warning and returns `false` from `isRevoked()`. An otherwise valid token can then be accepted even if it was previously revoked.

## 4. Spring Security stores the caller's identity for this request

After those checks pass, the filter creates an `Authentication` object and stores it in the security context.

```java
var authentication = new UsernamePasswordAuthenticationToken(
        claims.email(),
        null,
        authorities
);
SecurityContextHolder.getContext().setAuthentication(authentication);
```

The three constructor arguments have different jobs.

| Argument | Arya's example | Purpose |
| --- | --- | --- |
| Principal | `arya@example.com` | Identifies the caller |
| Credentials | `null` | The filter already validated the token, so it needs no password |
| Authorities | `ROLE_CUSTOMER` | Describes the permissions Spring can check using the token's role |

`SecurityContext` holds the `Authentication` object. `SecurityContextHolder` gives Spring access to that context on the thread processing the request. This is how a filter can establish the caller before the controller runs.

### What if Arya and Rahul call the same endpoint at the same time?

Each request has its own security context. Arya's request sees her email and Rahul's request sees his. Spring Security clears the context after processing so a later request on the same thread does not inherit the previous caller's identity.

## 5. Spring MVC passes the caller to the controller

Spring MVC supplies the authenticated caller to [AuthController.me()](../src/main/java/com/helpdesk/ai/controller/AuthController.java).

```java
@GetMapping("/me")
public ResponseEntity<CurrentUserResponse> me(Authentication authentication) {
    return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
}
```

`getName()` returns the email because the filter used that string as the principal. For Arya, the controller effectively calls `authService.getCurrentUser("arya@example.com")`. The service receives the email as a normal Java argument.

## 6. The service loads the current database record

```java
AppUser user = appUserRepository.findByEmailIgnoreCase(email)
        .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
```

[AuthServiceImpl.getCurrentUser()](../src/main/java/com/helpdesk/ai/service/impl/AuthServiceImpl.java) calls `appUserRepository.findByEmailIgnoreCase(email)`. This lets the endpoint return the current role and password-change requirement. If the account no longer exists, the service throws `ResourceNotFoundException` and the API returns HTTP 404.

## 7. Read the response

On success, the controller returns HTTP 200 with a [CurrentUserResponse](../src/main/java/com/helpdesk/ai/dto/response/CurrentUserResponse.java). The `userId` identifies the login account. The `mustChangePassword` flag tells the client whether the account requires a password change.

```json
{
  "userId": "550e8400-e29b-41d4-a716-446655440000",
  "email": "arya@example.com",
  "role": "CUSTOMER",
  "mustChangePassword": false
}
```

If the account's role changes after the token was issued, the role returned by `/me` can differ from the role the filter read from the token. Calling `/me` does not refresh the token.

### Troubleshooting in Postman

| HTTP status | Where the request stopped | What to check |
| --- | --- | --- |
| 401 Unauthorized | Spring Security could not establish an authenticated caller. | Check that the header contains one `Bearer` prefix and an unexpired, unrevoked token from this application. |
| 404 User account not found | The controller received an identity, but the repository found no matching email. | Check whether the account was deleted or its email changed after login. |
| 200 OK | The repository found the account. | Compare the returned email with the account used to obtain the token. |
