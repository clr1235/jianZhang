CREATE TABLE jianzhang.purchase_mapping (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  sku_id bigint NOT NULL REFERENCES jianzhang.product_sku,
  platform_id bigint NOT NULL,
  platform_kind varchar(16) NOT NULL DEFAULT 'PLATFORM' CHECK (platform_kind='PLATFORM'),
  supplier varchar(100) NOT NULL CHECK (btrim(supplier)<>''),
  domestic_sku varchar(100),
  purchase_url varchar(2048),
  recommended_spec varchar(500),
  reference_price jianzhang.amount CHECK (reference_price>=0),
  sale_pieces integer NOT NULL CHECK (sale_pieces>0),
  pack_pieces integer NOT NULL CHECK (pack_pieces>0),
  aliases jsonb NOT NULL CHECK (jsonb_typeof(aliases)='array'),
  status varchar(12) NOT NULL CHECK (status IN ('PENDING','CONFIRMED','DISABLED')),
  is_default boolean NOT NULL DEFAULT false,
  version integer NOT NULL DEFAULT 1 CHECK (version>0),
  created_at timestamptz NOT NULL DEFAULT now(),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  FOREIGN KEY (platform_id,platform_kind) REFERENCES jianzhang.common_ref(id,kind),
  CHECK (NOT is_default OR status='CONFIRMED'),
  CHECK (status<>'PENDING' OR aliases='[]'::jsonb)
);
CREATE UNIQUE INDEX purchase_mapping_default_idx ON jianzhang.purchase_mapping(sku_id) WHERE is_default;
CREATE INDEX purchase_mapping_sku_idx ON jianzhang.purchase_mapping(sku_id,status);
