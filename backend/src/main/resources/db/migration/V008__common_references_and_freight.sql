CREATE TABLE jianzhang.common_ref (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  kind varchar(16) NOT NULL CHECK (kind IN ('PLATFORM','WAREHOUSE','CARRIER')),
  ref_code varchar(32) NOT NULL CHECK (ref_code ~ '^[A-Z0-9_-]+$'),
  ref_name varchar(100) NOT NULL CHECK (btrim(ref_name) <> ''),
  city varchar(64),
  is_default boolean NOT NULL DEFAULT false,
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  UNIQUE (kind,ref_code),
  UNIQUE (id,kind),
  CHECK (city IS NULL OR kind='WAREHOUSE'),
  CHECK (NOT is_default OR enabled)
);

CREATE UNIQUE INDEX common_ref_default_idx ON jianzhang.common_ref(kind) WHERE is_default;

CREATE TABLE jianzhang.freight_quote (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  carrier_id bigint NOT NULL,
  carrier_kind varchar(16) GENERATED ALWAYS AS ('CARRIER') STORED,
  marketplace_id bigint NOT NULL REFERENCES jianzhang.marketplace,
  service_code varchar(64) NOT NULL CHECK (btrim(service_code) <> ''),
  effective_on date NOT NULL,
  price_per_kg numeric(19,4) NOT NULL CHECK (price_per_kg >= 0 AND price_per_kg <> 'NaN'),
  fixed_fee numeric(19,4) NOT NULL DEFAULT 0 CHECK (fixed_fee >= 0 AND fixed_fee <> 'NaN'),
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  FOREIGN KEY (carrier_id,carrier_kind) REFERENCES jianzhang.common_ref(id,kind),
  UNIQUE (carrier_id,marketplace_id,service_code,effective_on)
);
