package dz.dnd.erp.platform.internal.views.web;

import dz.dnd.erp.platform.api.SearchProvider;
import dz.dnd.erp.platform.internal.views.Favorite;
import dz.dnd.erp.platform.internal.views.SavedView;
import dz.dnd.erp.platform.internal.views.ViewService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform - Views, favourites and search")
class ViewController {

  record ViewDto(UUID id, String owner, String listKey, String name, Map<String, Object> definition, boolean shared,
      boolean defaultView) {
    static ViewDto of(SavedView v) {
      return new ViewDto(v.getId(), v.getOwner(), v.getListKey(), v.getName(), v.getDefinition(), v.isShared(),
          v.isDefaultView());
    }
  }

  record FavoriteDto(UUID id, String entityType, String entityId, String label, String link) {
    static FavoriteDto of(Favorite f) {
      return new FavoriteDto(f.getId(), f.getEntityType(), f.getEntityId(), f.getLabel(), f.getLink());
    }
  }

  private final ViewService service;

  ViewController(ViewService service) {
    this.service = service;
  }

  @GetMapping("/views")
  List<ViewDto> views(@RequestParam String listKey) {
    return service.views(listKey).stream().map(ViewDto::of).toList();
  }

  @PostMapping("/views")
  ViewDto save(@RequestBody ViewDto cmd) {
    return ViewDto.of(service.saveView(cmd.id(), cmd.listKey(), cmd.name(), cmd.definition(), cmd.shared(),
        cmd.defaultView()));
  }

  @DeleteMapping("/views/{id}")
  void deleteView(@PathVariable UUID id) {
    service.deleteView(id);
  }

  @GetMapping("/favorites")
  List<FavoriteDto> favorites() {
    return service.favorites().stream().map(FavoriteDto::of).toList();
  }

  @PostMapping("/favorites")
  FavoriteDto addFavorite(@RequestBody FavoriteDto cmd) {
    return FavoriteDto.of(service.addFavorite(cmd.entityType(), cmd.entityId(), cmd.label(), cmd.link()));
  }

  @DeleteMapping("/favorites/{id}")
  void removeFavorite(@PathVariable UUID id) {
    service.removeFavorite(id);
  }

  @GetMapping("/search")
  List<SearchProvider.Hit> search(@RequestParam String q, @RequestParam(defaultValue = "20") int limit) {
    return service.search(q, Math.min(limit, 100));
  }
}
