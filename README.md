# auth-service

Source: https://github.com/IngSisG10/auth-service (commit `bb2801230fabc93627f3eb8039cd9f675fef9e6e`).

Included: Models, repositories, user/permission services, exception handling and health endpoint.

## Configure manually

1. PostgreSQL URL, credentials and migrations/schema.
2. JWT issuer, audience and email/name claim namespace.
3. Service API key, CORS origins and security rules.
4. Wire JWT-dependent user and permission controllers and token validation. Review caller authorization before exposing permission grants.

No Docker, credentials, authentication configuration, deployment workflows or monitoring agents were copied.

Organization repository: https://github.com/IngSis26-G14/auth-service
