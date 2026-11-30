package dz.dnd.erp.platform.internal.views;

import dz.dnd.erp.platform.api.SearchProvider;
import dz.dnd.erp.platform.internal.common.Actors;
import dz.dnd.erp.platform.internal.common.Errors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saved list views, favourites and global search. */
@Service
@Transactional
public class ViewService {

  private final SavedViewRepository views;
  private final FavoriteRepository favorites;
  private final List<SearchProvider> providers;
  private final Actors actors;

  ViewService(SavedViewRepository views, FavoriteRepository favorites, List<SearchProvider> providers,
      Actors actors) {
    this.views = views;
    this.favorites = favorites;
    this.providers = providers;
    this.actors = actors;
  }

  @Transactional(readOnly = true)
  public List<SavedView> views(String listKey) {
    return views.visible(listKey, actors.current());
  }

  public SavedView saveView(UUID id, String listKey, String name, Map<String, Object> definition, boolean shared,
      boolean defaultView) {
    if (id == null) {
      return views.save(new SavedView(actors.current(), listKey, name, definition, shared, defaultView));
    }
    SavedView view = views.findById(id).orElseThrow(() -> Errors.notFound("SavedView", id));
    if (!view.getOwner().equals(actors.current())) {
      throw Errors.forbidden("ACCESS_DENIED", "saved view");
    }
    view.update(name, definition, shared, defaultView);
    return view;
  }

  public void deleteView(UUID id) {
    SavedView view = views.findById(id).orElseThrow(() -> Errors.notFound("SavedView", id));
    if (!view.getOwner().equals(actors.current())) {
      throw Errors.forbidden("ACCESS_DENIED", "saved view");
    }
    views.delete(view);
  }

  @Transactional(readOnly = true)
  public List<Favorite> favorites() {
    return favorites.findByOwnerOrderByLabel(actors.current());
  }

  public Favorite addFavorite(String entityType, String entityId, String label, String link) {
    return favorites.save(new Favorite(actors.current(), entityType, entityId, label, link));
  }

  public void removeFavorite(UUID id) {
    Favorite f = favorites.findById(id).orElseThrow(() -> Errors.notFound("Favorite", id));
    if (!f.getOwner().equals(actors.current())) {
      throw Errors.forbidden("ACCESS_DENIED", "favorite");
    }
    favorites.delete(f);
  }

  /** Each provider only returns what the current user may read. */
  @Transactional(readOnly = true)
  public List<SearchProvider.Hit> search(String q, int limit) {
    List<SearchProvider.Hit> hits = new ArrayList<>();
    if (q == null || q.trim().length() < 2) {
      return hits;
    }
    for (SearchProvider p : providers) {
      try {
        hits.addAll(p.search(q.trim(), limit));
      } catch (dz.dnd.erp.platform.api.BusinessException e) {
        // provider not authorised for this user: skip silently
      }
    }
    return hits.size() > limit ? hits.subList(0, limit) : hits;
  }
}
