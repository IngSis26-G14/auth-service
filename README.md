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

## Authorization integration tests

`./gradlew clean build` runs the original startup/component checks and the following suites:

- `PermissionServiceIntegrationTest`: registration, permission hierarchy, READ grants,
  repeated grants, WRITE preservation, revocation, owner-only listing and unregistration.
- `UserServiceIntegrationTest`: provisioning, repeated authentication, profile updates,
  absent optional claims, email filtering, requester exclusion and stable pagination.
- `PermissionLifecycleIntegrationTest`: the two-user lifecycle over MockMvc, including
  actual controllers, filter chains, services, repositories and PostgreSQL persistence.
- `SecurityFilterChainIntegrationTest`: API-key/JWT separation, human-token requirements,
  forbidden HTTP methods and unknown routes.

These suites share `PostgreSqlIntegrationTest`, extracted from the original context test.
Each class receives a fresh disposable PostgreSQL container and Spring context; test rows
are cleared before each test. Service tests use the real services' transactions, without
an outer test transaction. The existing migration and schema validation remain enabled.

HTTP tests use mock authenticated JWT principals or the mocked decoder. They verify
**authorization**, not JWT signature/issuer/audience/expiration validation. No snippet
content-edit endpoint exists here: write denial is checked through permission flags and
`hasPermission`. Retry semantics, concurrency and Docker-image verification are separate stages.
