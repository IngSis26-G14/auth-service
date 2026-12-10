CREATE TABLE users (
                       id VARCHAR(255) PRIMARY KEY,
                       email VARCHAR(255),
                       name VARCHAR(255)
);

CREATE TABLE snippet_permissions (
                                     id UUID PRIMARY KEY,
                                     snippet_id UUID NOT NULL,
                                     user_id VARCHAR(255) NOT NULL,
                                     permission VARCHAR(255) NOT NULL,

                                     CONSTRAINT fk_snippet_permission_user
                                         FOREIGN KEY (user_id)
                                             REFERENCES users(id),

                                     CONSTRAINT uq_snippet_user
                                         UNIQUE (snippet_id, user_id),

                                     CONSTRAINT chk_permission_type
                                         CHECK (permission IN ('READ', 'WRITE', 'OWNER'))
);

CREATE INDEX idx_snippet_permissions_user_id
    ON snippet_permissions(user_id);

CREATE UNIQUE INDEX uq_snippet_owner
    ON snippet_permissions(snippet_id)
    WHERE permission = 'OWNER';

