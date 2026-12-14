CREATE TABLE snippet_ownership_lifecycle (
    snippet_id UUID PRIMARY KEY,
    owner_id VARCHAR(255) NOT NULL REFERENCES users(id),
    state VARCHAR(16) NOT NULL CHECK (state IN ('REGISTERED', 'DELETED'))
);

INSERT INTO snippet_ownership_lifecycle (snippet_id, owner_id, state)
SELECT snippet_id, user_id, 'REGISTERED'
FROM snippet_permissions
WHERE permission = 'OWNER';
