# User registration flow

This diagram shows how `POST /api/v1/auth/register` validates a request, checks for duplicate emails, and creates a login account linked to a customer or support agent profile. Customers can register themselves. Only admins can register support agents.

Follow each branch to see which HTTP response the caller receives.

```mermaid
flowchart TD
    A["POST /api/v1/auth/register"] --> B{"Role supplied?"}
    B -->|Missing, null or blank| C["400 · Role is required"]
    B -->|Yes| D{"Known UserRole?"}
    D -->|No| E["400 · Invalid user role. Use CUSTOMER or AGENT."]
    D -->|Yes| F{"Request fields valid?"}
    F -->|No| G["400 · Field validation errors"]
    F -->|Yes| H{"Requested role"}
    H -->|ADMIN| I["400 · Only CUSTOMER and AGENT can register"]
    H -->|AGENT| J{"Caller has ADMIN role?"}
    J -->|No| K["403 · Only admins can register agents"]
    J -->|Yes| L["Trim and lowercase email"]
    H -->|CUSTOMER| L
    L --> M{"Email exists in users, customers or agents?"}
    M -->|Yes| N["409 · Email already registered"]
    M -->|No| O["Hash password and save AppUser"]
    O --> P{"Registered role"}
    P -->|CUSTOMER| Q["Link customer profile to AppUser and save"]
    P -->|AGENT| R["Link agent profile to AppUser and save"]
    Q --> S{"Created by an admin?"}
    R --> S
    S -->|Yes| T["201 Created · Temporary password, no JWT"]
    S -->|No| U["201 Created · Customer signed in with JWT"]
```

## First login with a temporary password

When an administrator supplies a password for an agent or customer, the registration response contains `mustChangePassword: true`, null token fields and `expiresIn: 0`. The administrator stays signed in as themselves.

1. The account owner signs in at `POST /api/v1/auth/login` using the temporary password.
2. The restricted JWT grants access to `GET /api/v1/auth/me`, `POST /api/v1/auth/change-password` and `POST /api/v1/auth/logout`. Business APIs return HTTP 403.
3. The owner submits the current password and a different new password to the change-password endpoint, then signs in again. Only the new JWT grants the account's usual role permissions.

The signed `mustChangePassword` claim is required. Sessions created before this claim was introduced need a fresh login.
