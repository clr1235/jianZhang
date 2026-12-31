ALTER TABLE jianzhang.sales_order ADD UNIQUE (id,store_id);

CREATE TABLE jianzhang.purchase_order (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES jianzhang.store,
  sales_order_id bigint UNIQUE,
  platform_id bigint REFERENCES jianzhang.common_ref,
  warehouse_id bigint REFERENCES jianzhang.common_ref,
  purchase_no varchar(100),
  purchased_on date NOT NULL,
  total jianzhang.amount NOT NULL CHECK (total>=0),
  goods jianzhang.amount CHECK (goods>=0),
  freight jianzhang.amount CHECK (freight>=0),
  note varchar(500),
  created_by bigint NOT NULL REFERENCES jianzhang.app_user,
  updated_by bigint NOT NULL REFERENCES jianzhang.app_user,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  version integer NOT NULL DEFAULT 1 CHECK (version>0),
  FOREIGN KEY (sales_order_id,store_id) REFERENCES jianzhang.sales_order(id,store_id),
  CHECK ((goods IS NULL AND freight IS NULL) OR
    (goods IS NOT NULL AND freight IS NOT NULL AND total=goods+freight))
);
CREATE UNIQUE INDEX purchase_number_idx ON jianzhang.purchase_order
  (store_id,coalesce(platform_id,0),purchase_no) WHERE purchase_no IS NOT NULL;
CREATE INDEX purchase_scope_idx ON jianzhang.purchase_order(store_id,created_by,purchased_on);

CREATE TABLE jianzhang.purchase_item (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  purchase_id bigint NOT NULL REFERENCES jianzhang.purchase_order,
  sales_item_id bigint REFERENCES jianzhang.sales_item ON DELETE SET NULL,
  product_name varchar(160) NOT NULL CHECK (btrim(product_name)<>''),
  actual_spec varchar(500),
  quantity integer NOT NULL CHECK (quantity>0)
);
CREATE INDEX purchase_lines_idx ON jianzhang.purchase_item(purchase_id,id);
CREATE INDEX purchase_sales_line_idx ON jianzhang.purchase_item(sales_item_id);
