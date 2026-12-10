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

## Build and tests

Use Java 21 and start Docker Desktop (or another Docker daemon), then run:

```sh
./gradlew build
```

The application context tests start a disposable PostgreSQL container using Testcontainers.
Flyway migrates that empty database and Hibernate validates the schema. The tests override
all database connection settings, so they do not connect to the development `authdb` database.
Docker must be available; the first run needs network access to download the PostgreSQL image.

Test-only issuer, audience, namespace, internal key and CORS settings are supplied by the
context test. Its JWT decoder is mocked, so no Auth0 login, credentials, `.env` file or
live tenant is needed. These tests verify application startup and basic security routing,
not token signatures, issuer, audience or expiration validation.

Run only the security component tests without Docker:

```sh
./gradlew test --tests '*security.*'
```

Test results are available in `build/reports/tests/test/index.html`.
Production configuration still requires the environment variables in `.env.example`.
