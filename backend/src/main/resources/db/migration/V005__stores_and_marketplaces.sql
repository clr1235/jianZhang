CREATE TABLE jianzhang.store (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_code varchar(32) NOT NULL UNIQUE CHECK (store_code ~ '^[A-Z0-9_-]+$'),
  store_name varchar(100) NOT NULL CHECK (btrim(store_name) <> ''),
  default_fulfillment varchar(8) NOT NULL DEFAULT 'FBM' CHECK (default_fulfillment = 'FBM'),
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0)
);

CREATE TABLE jianzhang.marketplace (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  site_code varchar(16) NOT NULL UNIQUE CHECK (site_code ~ '^[A-Z0-9_-]+$'),
  site_name varchar(64) NOT NULL CHECK (btrim(site_name) <> ''),
  currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
  time_zone varchar(64) NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0)
);

CREATE TABLE jianzhang.store_site (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES jianzhang.store,
  marketplace_id bigint NOT NULL REFERENCES jianzhang.marketplace,
  is_default boolean NOT NULL DEFAULT false,
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  UNIQUE (store_id, marketplace_id),
  CHECK (NOT is_default OR enabled)
);

CREATE UNIQUE INDEX store_site_default_idx ON jianzhang.store_site (store_id) WHERE is_default;
CREATE INDEX store_site_marketplace_idx ON jianzhang.store_site (marketplace_id) WHERE enabled;

ALTER TABLE jianzhang.app_user ADD FOREIGN KEY (default_store_id) REFERENCES jianzhang.store;
ALTER TABLE jianzhang.audit_event ADD FOREIGN KEY (store_id) REFERENCES jianzhang.store;
