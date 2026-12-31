package com.jianzhang.settings;

import com.jianzhang.auth.Profile;
import com.jianzhang.settings.Catalog.Site;
import com.jianzhang.settings.Catalog.SiteInput;
import com.jianzhang.settings.Catalog.Store;
import com.jianzhang.settings.Catalog.StoreInput;
import com.jianzhang.settings.CatalogMapper.Link;
import java.time.ZoneId;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class CatalogService {
  static final class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final CatalogMapper mapper;
  private static final Set<String> TIME_ZONES = ZoneId.getAvailableZoneIds();

  CatalogService(CatalogMapper mapper) {
    this.mapper = mapper;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Catalog read(Profile user) {
    boolean admin = "ADMIN".equals(user.roleCode());
    var allowed = admin ? Set.<Long>of() : Set.copyOf(mapper.authorized(user.id()));
    if (!admin && allowed.isEmpty()) {
      return new Catalog(List.of(), List.of(), null);
    }
    var byStore = mapper.links().stream().collect(Collectors.groupingBy(Link::storeId));
    var stores =
        mapper.stores().stream()
            .filter(row -> admin || allowed.contains(row.id()))
            .map(
                row -> {
                  var links = byStore.getOrDefault(row.id(), List.of());
                  return new Store(
                      row.id(),
                      row.code(),
                      row.name(),
                      row.enabled(),
                      row.version(),
                      row.fulfillment(),
                      links.stream().map(Link::siteId).toList(),
                      links.stream()
                          .filter(Link::primarySite)
                          .map(Link::siteId)
                          .findFirst()
                          .orElse(null));
                })
            .toList();
    var siteIds =
        stores.stream().flatMap(store -> store.siteIds().stream()).collect(Collectors.toSet());
    var sites =
        mapper.sites().stream()
            .filter(site -> admin || (site.enabled() && siteIds.contains(site.id())))
            .toList();
    Long preferred = mapper.defaultStore(user.id());
    return new Catalog(
        stores,
        sites,
        admin || (preferred != null && allowed.contains(preferred)) ? preferred : null);
  }

  @Transactional
  public long saveSite(Long id, SiteInput input, long actor) {
    if (!TIME_ZONES.contains(input.timeZone())) {
      throw new Conflict("请选择有效的业务时区");
    }
    try {
      Currency.getInstance(input.currency());
    } catch (IllegalArgumentException ex) {
      throw new Conflict("请输入有效的三位币种代码");
    }
    mapper.lockChanges();
    long key;
    if (id == null) {
      key = mapper.addSite(input, actor);
    } else {
      if (!input.enabled() && mapper.linked(id)) {
        throw new Conflict("仍有店铺开通此站点，请先在店铺管理中取消关联");
      }
      checkVersion(mapper.editSite(id, input, actor));
      key = id;
    }
    mapper.audit(actor, null, "marketplace", key, id == null ? "CREATE" : "UPDATE");
    return key;
  }

  @Transactional
  public long saveStore(Long id, StoreInput input, long actor) {
    mapper.lockChanges();
    validateSites(input);
    long key;
    if (id == null) {
      key = mapper.addStore(input, actor);
    } else {
      checkVersion(mapper.editStore(id, input, actor));
      key = id;
    }
    updateLinks(key, input, actor);
    if (input.defaultStore()) {
      mapper.setDefault(key, actor);
    } else {
      mapper.clearDefault(key, actor, !input.enabled());
    }
    mapper.audit(actor, key, "store", key, id == null ? "CREATE" : "UPDATE");
    return key;
  }

  private void validateSites(StoreInput input) {
    var selected = new HashSet<>(input.siteIds());
    if (selected.size() != input.siteIds().size()) {
      throw new Conflict("请勿重复选择站点");
    }
    if (!input.enabled() && input.defaultStore()) {
      throw new Conflict("停用的店铺不能设为默认店铺");
    }
    if (input.enabled() && input.defaultSiteId() == null) {
      throw new Conflict("启用店铺需选择默认站点");
    }
    if (input.defaultSiteId() != null && !selected.contains(input.defaultSiteId())) {
      throw new Conflict("默认站点必须为该店铺已开通的站点");
    }
    var available =
        mapper.sites().stream().filter(Site::enabled).map(Site::id).collect(Collectors.toSet());
    if (!available.containsAll(selected)) {
      throw new Conflict("站点不存在或已停用，请刷新后重新选择");
    }
  }

  private void updateLinks(long store, StoreInput input, long actor) {
    for (var link : mapper.links()) {
      if (link.storeId() == store && !input.siteIds().contains(link.siteId())) {
        mapper.closeSite(store, link.siteId(), actor);
      }
    }
    // Demote the previous default before promoting its replacement (partial unique index).
    for (Long site : input.siteIds()) {
      if (!site.equals(input.defaultSiteId())) {
        mapper.openSite(store, site, false, actor);
      }
    }
    if (input.defaultSiteId() != null) {
      mapper.openSite(store, input.defaultSiteId(), true, actor);
    }
  }

  private static void checkVersion(int changed) {
    if (changed != 1) {
      throw new Conflict("记录已变更或编码不一致，请刷新后重试");
    }
  }
}
