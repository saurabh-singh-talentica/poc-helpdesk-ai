# Can another application's JWT access HelpDesk AI?

**Matching JWT claims alone are insufficient to access a protected HelpDesk AI API.** Even if another application puts the same email, user ID, role and issuer into a token, HelpDesk AI rejects it if the signature fails verification.

Suppose you sign in to both HelpDesk AI and a banking app. You then call `GET /api/v1/auth/me` with the banking app's token. HelpDesk AI checks the bearer token on that request. Your earlier HelpDesk login does not make the banking token valid.

## Why identical claims can produce different signatures

A signed JWT has three parts separated by dots. The **header** identifies the algorithm, the **payload** contains the claims, and the **signature** lets HelpDesk AI verify the first two parts using its configured key.

Imagine both apps use HS256 and produce exactly the same encoded header and payload. Only their signing keys differ. The letters below stand for the encoded token parts.

| Application | Input to signing | Signing key | Resulting JWT |
| --- | --- | --- | --- |
| HelpDesk AI | `H.P` | HelpDesk key | `H.P.signatureA` |
| Banking app | `H.P` | Banking key | `H.P.signatureB` |

When HelpDesk AI receives `H.P.signatureB`, it calculates the expected signature for `H.P` using its own key. It gets `signatureA`. The comparison fails, so the application never uses the banking token's role to grant access.

## Where the key comes from

Spring maps `app.jwt.secret` into [JwtProperties](../src/main/java/com/helpdesk/ai/security/JwtProperties.java). The [JwtService](../src/main/java/com/helpdesk/ai/security/JwtService.java) constructor stores the secret as bytes in an instance field.

```java
this.secretBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
```

That field explains why `sign(data)` needs only one argument. The method gets the key from `secretBytes` and the encoded header and payload from `data`.

```java
Mac mac = Mac.getInstance(HMAC_ALG);
mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
```

At login, `generateAccessToken()` encodes the result as the third part of the JWT. The secret stays on the server. On a later request, `parseAndValidate()` uses the same method to calculate the expected signature and compares it with the one supplied by the caller.

```java
byte[] expectedSig = sign(parts[0] + "." + parts[1]);
byte[] providedSig = URL_DECODER.decode(parts[2]);
if (!MessageDigest.isEqual(expectedSig, providedSig)) {
    return Optional.empty();
}
```

## What happens on a protected request?

The [JWT filter](../src/main/java/com/helpdesk/ai/security/JwtAuthenticationFilter.java) runs these checks for a bearer token when the request has no existing authentication.

```mermaid
flowchart TD
    A[Read bearer token] --> B{Three parts and HS256?}
    B -->|No| X[Skip JWT authentication]
    B -->|Yes| C{Signature matches the HelpDesk key?}
    C -->|No| X
    C -->|Yes| D{Issuer, expiration and required claims valid?}
    D -->|No| X
    D -->|Yes| E{Redis confirms token ID is revoked?}
    E -->|Yes| X
    E -->|No| F[Authenticate with the token email and role]
    F --> G[Spring Security checks endpoint permissions]
    X --> H[Protected request denied]
```

The current [revocation check](jwt-token-revocation.md) returns `false` if Redis cannot be reached. An otherwise valid token can pass that check during an outage.

## When could another app's token work?

| What the caller sends | What HelpDesk AI does |
| --- | --- |
| A token signed with a different key, even with identical claims | Rejects the signature. |
| A token signed with the same key but a different issuer (`iss`) | Rejects the issuer. |
| A token signed with the same key and expected issuer | Can authenticate the caller if the remaining checks pass. |
| A genuine HelpDesk AI bearer token sent from a different client | Applies the same checks as it would for the HelpDesk frontend. |

The **issuer** (`iss`) identifies who issued the token. The **audience** (`aud`) identifies which API should accept it. HelpDesk AI currently checks the issuer and skips audience validation.

If one trusted login service issues tokens for several APIs, it should include an audience and HelpDesk AI should require its own audience before accepting a token. This lets the API distinguish a banking token from a HelpDesk token issued by the same service. See [RFC 8725, section 3.9](https://www.rfc-editor.org/rfc/rfc8725.html#section-3.9).

Independent applications should keep separate HS256 secrets. Any service holding the same signing secret can also create tokens with the expected issuer and audience.
