CREATE TABLE jianzhang.fx_rate (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$' AND currency <> 'CNY'),
  effective_on date NOT NULL,
  rate_to_cny numeric(20,10) NOT NULL CHECK (rate_to_cny > 0 AND rate_to_cny <> 'NaN'),
  note varchar(255),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  UNIQUE(currency, effective_on)
);
