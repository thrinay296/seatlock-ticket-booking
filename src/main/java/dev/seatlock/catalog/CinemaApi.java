package dev.seatlock.catalog;

import com.google.zxing.*;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import java.io.*;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class CinemaApi {
  private final Metadata metadata;
  private final Discovery data;
  private final Programme programme;
  private final JdbcTemplate db;

  CinemaApi(Metadata metadata, Discovery data, Programme programme, JdbcTemplate db) {
    this.metadata = metadata;
    this.data = data;
    this.programme = programme;
    this.db = db;
  }

  @GetMapping("/catalog/cities")
  Object cities() {
    return data.cities();
  }

  @GetMapping("/catalog/movies")
  Object movies(
      @RequestParam int city,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String language,
      @RequestParam(defaultValue = "0") int offset) {
    return data.movies(city).stream()
        .filter(
            m ->
                m.get("name")
                        .toString()
                        .toLowerCase(Locale.ROOT)
                        .contains(q.toLowerCase(Locale.ROOT))
                    && m.get("languages").toString().contains(language))
        .skip(Math.max(0, offset))
        .limit(150)
        .toList();
  }

  @GetMapping("/catalog/venues")
  Object venues(@RequestParam int city) {
    return data.venues(city);
  }

  @GetMapping("/catalog/times")
  Object times(
      @RequestParam int city,
      @RequestParam long event,
      @RequestParam(defaultValue = "0") int offset) {
    return data.times(city, event, offset);
  }

  @GetMapping("/admin/stats")
  Object stats() {
    return data.stats();
  }

  @PostMapping("/admin/sync")
  Object sync() throws IOException {
    programme.importSnapshot();
    var result = metadata.refresh();
    programme.schedule();
    data.clear();
    return Map.of("result", result);
  }

  @GetMapping(value = "/tickets/{id}/qr", produces = "image/png")
  ResponseEntity<byte[]> qr(Principal p, @PathVariable UUID id)
      throws IOException, WriterException {
    if (!db.queryForObject(
        "select exists(select from reservations where id=? and owner_id=? and status='BOOKED')",
        Boolean.class,
        id,
        Long.valueOf(p.getName()))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var bytes = new ByteArrayOutputStream();
    MatrixToImageWriter.writeToStream(
        new MultiFormatWriter().encode("SeatLock DEMO " + id, BarcodeFormat.QR_CODE, 220, 220),
        "PNG",
        bytes);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(bytes.toByteArray());
  }
}
