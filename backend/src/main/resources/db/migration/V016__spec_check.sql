-- Sales lines may be removed. Keep their original identity and values in the check snapshot.
CREATE TABLE jianzhang.spec_check (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  purchase_id bigint NOT NULL REFERENCES jianzhang.purchase_order,
  order_id bigint NOT NULL REFERENCES jianzhang.sales_order,
  sales_item_id bigint NOT NULL,
  purchase_version integer NOT NULL,
  order_version integer NOT NULL,
  result varchar(12) NOT NULL CHECK (result IN ('PASS','REVIEW','MISMATCH')),
  snapshot jsonb NOT NULL CHECK (jsonb_typeof(snapshot)='object'),
  checked_by bigint NOT NULL REFERENCES jianzhang.app_user,
  checked_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX spec_check_line_history ON jianzhang.spec_check(purchase_id,order_id,sales_item_id,id DESC);
