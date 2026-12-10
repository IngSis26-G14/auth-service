# Implementation plan

1. Preserve endpoint paths, DTO shapes, READ-only grants and existing registration semantics.
2. Make internal authentication explicit; restrict public HTTP methods; configure browser CORS.
3. Validate request bodies, classify framework errors, log unexpected failures safely.
4. Serialize permission mutations on owner rows; use targeted permission lookups and stable pagination.
5. Add automated unit, MVC, JWT-decoder and isolated PostgreSQL lifecycle/concurrency tests.
6. Add container packaging, CI, coverage and operational/API documentation.
7. Execute build, tests, coverage and container verification; record actual results and remaining gaps.

Initial assessment: V1 already enforces foreign keys, permission values, unique snippet/user and a partial unique OWNER index. JWT issuer/audience configuration exists. Human identity is centralized. Internal authentication relies on a filter plus permitAll. DTO validation is missing; generic advice masks framework errors. Permission mutations race; email lookup assumes uniqueness. Only an environment-dependent context test exists. No Docker or CI configuration exists.
