package dev.seatlock.catalog;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class CatalogController {
  private final Catalog catalog;

  CatalogController(Catalog catalog) {
    this.catalog = catalog;
  }

  @GetMapping("/catalog/shows")
  List<Map<String, Object>> shows() {
    return catalog.shows();
  }

  @GetMapping("/catalog/shows/{id}/seats")
  List<Map<String, Object>> seats(@PathVariable long id) {
    return catalog.seats(id);
  }

  @GetMapping("/admin/resources")
  Map<String, Object> resources() {
    return catalog.resources();
  }

  @PostMapping("/admin/events")
  void addEvent(@Valid @RequestBody Catalog.Event body) {
    catalog.add(body);
  }

  @PostMapping("/admin/theatres")
  void addVenue(@Valid @RequestBody Catalog.Venue body) {
    catalog.add(body);
  }

  @PostMapping("/admin/screens")
  void addScreen(@Valid @RequestBody Catalog.Screen body) {
    catalog.add(body);
  }

  @PostMapping("/admin/shows")
  void addShow(@Valid @RequestBody Catalog.Show body) {
    catalog.add(body);
  }

  @DeleteMapping("/admin/{type}/{id}")
  void remove(@PathVariable String type, @PathVariable long id) {
    catalog.remove(type, id);
  }
}
