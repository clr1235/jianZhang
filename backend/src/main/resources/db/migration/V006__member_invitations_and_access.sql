CREATE TABLE jianzhang.user_invite (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id bigint NOT NULL REFERENCES jianzhang.app_user,
  token_hash varchar(255) NOT NULL UNIQUE,
  expires_at timestamptz NOT NULL,
  used_at timestamptz,
  revoked_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  CHECK (expires_at > created_at),
  CHECK (used_at IS NULL OR revoked_at IS NULL)
);

CREATE UNIQUE INDEX user_invite_pending_idx ON jianzhang.user_invite(user_id)
  WHERE used_at IS NULL AND revoked_at IS NULL;

CREATE TABLE jianzhang.store_access (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id bigint NOT NULL REFERENCES jianzhang.app_user,
  store_id bigint NOT NULL REFERENCES jianzhang.store,
  enabled boolean NOT NULL DEFAULT true,
  can_view_profit boolean NOT NULL DEFAULT false,
  can_export boolean NOT NULL DEFAULT false,
  can_void boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  UNIQUE (user_id, store_id),
  CHECK (enabled OR NOT (can_view_profit OR can_export OR can_void))
);

CREATE INDEX store_access_store_idx ON jianzhang.store_access(store_id, enabled, user_id);
