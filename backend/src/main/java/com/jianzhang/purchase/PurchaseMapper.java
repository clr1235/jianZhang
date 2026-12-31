package com.jianzhang.purchase;

import com.jianzhang.purchase.Purchases.Filter;
import com.jianzhang.purchase.Purchases.Header;
import com.jianzhang.purchase.Purchases.Input;
import com.jianzhang.purchase.Purchases.Line;
import com.jianzhang.purchase.Purchases.Scope;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface PurchaseMapper {
  String ACCESS =
      """
   FROM purchase_order p JOIN store s ON p.store_id=s.id
   LEFT JOIN sales_order o ON o.id=p.sales_order_id
   LEFT JOIN store_site ss ON ss.store_id=p.store_id AND ss.marketplace_id=o.marketplace_id
   LEFT JOIN marketplace m ON m.id=o.marketplace_id
   WHERE (#{scope.admin} OR (s.enabled AND EXISTS (SELECT FROM store_access a
     WHERE a.store_id=p.store_id AND a.user_id=#{scope.actor} AND a.enabled)
     AND ((o.id IS NULL AND p.created_by=#{scope.actor}) OR
       (o.created_by=#{scope.actor} AND ss.enabled AND m.enabled))))
   """;
  String COLUMNS =
      """
   SELECT p.id,p.store_id,s.store_name,p.sales_order_id,o.amazon_order_no,p.platform_id,
     p.warehouse_id,p.purchase_no,p.purchased_on,p.total,p.goods,p.freight,p.note,p.version,
     (#{scope.admin} OR p.created_by=#{scope.actor}) AS can_unlink
   """;
  String FILTERS =
      """
   AND p.store_id=coalesce(#{f.storeId},p.store_id)
   AND (CAST(#{f.salesOrderId} AS bigint) IS NULL OR p.sales_order_id=#{f.salesOrderId})
   AND (NOT #{f.unlinked} OR p.sales_order_id IS NULL)
   AND (#{f.keyword}='' OR strpos(lower(p.purchase_no),lower(#{f.keyword}))>0
     OR strpos(lower(o.amazon_order_no),lower(#{f.keyword}))>0
     OR EXISTS(SELECT FROM purchase_item i WHERE i.purchase_id=p.id
       AND strpos(lower(i.product_name),lower(#{f.keyword}))>0))
   """;

  @Select(
      COLUMNS
          + ACCESS
          + FILTERS
          + " ORDER BY p.purchased_on DESC,p.id DESC LIMIT #{size} OFFSET #{offset}")
  List<Header> list(Scope scope, Filter f, int size, long offset);

  @Select("SELECT count(*) " + ACCESS + FILTERS)
  long count(Scope scope, Filter f);

  @Select(COLUMNS + ACCESS + " AND p.id=#{id}")
  Header find(Scope scope, long id);

  @Select(COLUMNS + ACCESS + " AND p.id=#{id} FOR UPDATE OF p")
  Header lock(Scope scope, long id);

  @Select(
      """
   SELECT s.id FROM store s WHERE s.id=#{store} AND s.enabled AND (#{scope.admin}
     OR EXISTS(SELECT FROM store_access a WHERE a.store_id=s.id AND a.user_id=#{scope.actor} AND a.enabled))
   FOR SHARE
   """)
  Long store(Scope scope, long store);

  @Select(
      """
   SELECT o.id FROM sales_order o JOIN store_site ss ON ss.store_id=o.store_id
     AND ss.marketplace_id=o.marketplace_id JOIN marketplace m ON m.id=o.marketplace_id
   WHERE o.id=#{id} AND o.store_id=#{store} AND (#{scope.admin} OR
     (o.created_by=#{scope.actor} AND ss.enabled AND m.enabled)) FOR UPDATE OF o
   """)
  Long target(Scope scope, long store, long id);

  @Select("SELECT id FROM common_ref WHERE enabled AND kind=#{kind} AND id=#{id} FOR SHARE")
  Long reference(long id, String kind);

  @Select(
      value =
          """
   INSERT INTO purchase_order(store_id,sales_order_id,platform_id,warehouse_id,purchase_no,
    purchased_on,total,goods,freight,note,created_by,updated_by)
   VALUES(#{i.storeId},#{i.salesOrderId},#{i.platformId},#{i.warehouseId},nullif(trim(#{i.purchaseNo}),''),
    #{i.purchasedOn},#{i.total},#{i.goods},#{i.freight},#{i.note},#{actor},#{actor}) RETURNING id
   """,
      affectData = true)
  long create(Input i, long actor);

  @Update(
      """
   UPDATE purchase_order SET platform_id=#{i.platformId},warehouse_id=#{i.warehouseId},
     purchase_no=nullif(trim(#{i.purchaseNo}),''),purchased_on=#{i.purchasedOn},total=#{i.total},
     goods=#{i.goods},freight=#{i.freight},note=#{i.note},version=version+1,updated_by=#{actor},updated_at=now()
   WHERE id=#{id}
   """)
  void edit(long id, Input i, long actor);

  @Update(
      """
   UPDATE purchase_order SET sales_order_id=#{target},updated_by=#{actor},updated_at=now(),version=version+1
   WHERE id=#{id}
   """)
  void link(long id, Long target, long actor);

  @Select(
      "SELECT id,sales_item_id,product_name,actual_spec,quantity FROM purchase_item WHERE purchase_id=#{id} ORDER BY id")
  List<Line> items(long id);

  @Select("SELECT id FROM sales_item WHERE order_id=#{orderId}")
  List<Long> salesItems(long orderId);

  @Insert(
      """
   INSERT INTO purchase_item(purchase_id,sales_item_id,product_name,actual_spec,quantity)
   VALUES(#{id},#{line.salesItemId},trim(#{line.name}),#{line.actualSpec},#{line.quantity})
   """)
  void add(long id, Line line);

  @Update(
      """
   UPDATE purchase_item SET sales_item_id=#{line.salesItemId},product_name=trim(#{line.name}),
    actual_spec=#{line.actualSpec},quantity=#{line.quantity} WHERE purchase_id=#{id} AND id=#{line.id}
   """)
  void update(long id, Line line);

  @Update("UPDATE purchase_item SET sales_item_id=NULL WHERE purchase_id=#{id}")
  void clearMatches(long id);

  @Delete("DELETE FROM purchase_item WHERE purchase_id=#{id} AND id=#{lineId}")
  void remove(long id, long lineId);

  @Insert(
      """
   INSERT INTO audit_event(actor_type,actor_id,store_id,entity_type,entity_id,action,change_set)
   VALUES('USER',#{actor},#{store},'purchase_order',#{id},#{action},CAST(#{changes} AS jsonb))
   """)
  void audit(long actor, long store, long id, String action, String changes);
}
