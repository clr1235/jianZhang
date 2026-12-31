CREATE TABLE jianzhang.cash_account (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  alias varchar(64) NOT NULL CHECK (btrim(alias) <> ''),
  kind varchar(16) NOT NULL CHECK (kind IN ('BANK','CROSS_BORDER','WALLET','OTHER')),
  currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
  last_four varchar(4) CHECK (last_four ~ '^[0-9]{4}$'),
  opening_balance jianzhang.amount NOT NULL,
  enabled boolean NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  UNIQUE (id, currency),
  UNIQUE (alias, currency)
);

CREATE TABLE jianzhang.account_use (
  account_id bigint NOT NULL,
  currency varchar(3) NOT NULL,
  store_id bigint NOT NULL REFERENCES jianzhang.store,
  purpose varchar(16) NOT NULL CHECK (purpose IN ('PAYOUT','PURCHASE','FREIGHT','OTHER')),
  is_default boolean NOT NULL,
  PRIMARY KEY (account_id,store_id,purpose),
  FOREIGN KEY (account_id,currency) REFERENCES jianzhang.cash_account(id,currency)
);

CREATE UNIQUE INDEX account_use_default_idx
  ON jianzhang.account_use(store_id,currency,purpose) WHERE is_default;
