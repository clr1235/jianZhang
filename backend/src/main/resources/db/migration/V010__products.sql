CREATE TABLE jianzhang.product (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL,
  marketplace_id bigint NOT NULL,
  product_name varchar(160) NOT NULL CHECK (btrim(product_name) <> ''),
  check_mode varchar(12) NOT NULL DEFAULT 'UNSET' CHECK (check_mode IN ('UNSET','BASIC','SPEC')),
  enabled boolean NOT NULL,
  version integer NOT NULL DEFAULT 1 CHECK (version > 0),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (store_id,marketplace_id) REFERENCES jianzhang.store_site(store_id,marketplace_id),
  UNIQUE (id,store_id,marketplace_id)
);

CREATE TABLE jianzhang.product_sku (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  product_id bigint NOT NULL,
  store_id bigint NOT NULL,
  marketplace_id bigint NOT NULL,
  seller_sku varchar(100) NOT NULL CHECK (btrim(seller_sku) <> ''),
  attributes jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(attributes)='object'),
  enabled boolean NOT NULL,
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (product_id,store_id,marketplace_id)
    REFERENCES jianzhang.product(id,store_id,marketplace_id),
  UNIQUE (store_id,marketplace_id,seller_sku)
);
CREATE INDEX product_sku_product_idx ON jianzhang.product_sku(product_id,id);
