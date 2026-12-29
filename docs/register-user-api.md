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
    Q --> S["Build AuthResponse"]
    R --> S
    S --> T["201 Created · AuthResponse"]
```
