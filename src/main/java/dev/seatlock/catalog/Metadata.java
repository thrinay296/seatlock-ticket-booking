package dev.seatlock.catalog;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class Metadata {
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final String token;
  private final ObjectMapper mapper;
  private final Discovery discovery;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private Instant retry = Instant.MIN;

  Metadata(
      JdbcTemplate db,
      TransactionTemplate tx,
      @Value("${TMDB_TOKEN:}") String token,
      ObjectMapper mapper,
      Discovery discovery) {
    this.db = db;
    this.tx = tx;
    this.token = token;
    this.mapper = mapper;
    this.discovery = discovery;
  }

  private JsonNode fetch(String path) throws IOException, InterruptedException {
    var request =
        HttpRequest.newBuilder(URI.create("https://api.themoviedb.org/3/" + path))
            .timeout(Duration.ofSeconds(10))
            .header("Authorization", "Bearer " + token)
            .build();
    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() == 429)
      retry =
          Instant.now()
              .plusSeconds(
                  Math.max(60, response.headers().firstValueAsLong("Retry-After").orElse(3600)));
    if (response.statusCode() != 200) throw new IOException("provider unavailable");
    return mapper.readTree(response.body());
  }

  private static String names(JsonNode list, int limit) {
    return StreamSupport.stream(list.spliterator(), false)
        .limit(limit)
        .map(x -> x.path("name").asText())
        .collect(Collectors.joining(", "));
  }

  private static String art(JsonNode movie, String key, String size) {
    String path = movie.path(key).asText("");
    return path.matches("/[a-zA-Z0-9]+[.](jpg|png)")
        ? "https://image.tmdb.org/t/p/" + size + path
        : null;
  }

  @Scheduled(cron = "0 20 3 * * *", zone = "Asia/Kolkata")
  synchronized String refresh() {
    if (token.isBlank()) return "Snapshot only · TMDB token absent";
    if (Instant.now().isBefore(retry)) return "Provider rate limited";
    int imported = 0;
    try {
      var today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
      for (String lang :
          db.queryForList("select code from languages order by code", String.class)) {
        var results =
            fetch(
                "discover/movie?region=IN&with_release_type=2%7C3&release_date.gte="
                    + today.minusDays(30)
                    + "&release_date.lte="
                    + today.plusDays(30)
                    + "&with_original_language="
                    + lang);
        int count = 0;
        for (var film : results.path("results")) {
          if (count >= 10) break;
          long id = film.path("id").asLong();
          if (id <= 0) continue;
          Thread.sleep(250);
          var detail = fetch("movie/" + id + "?append_to_response=credits,videos,release_dates");
          LocalDate date = null;
          String cert = null;
          for (var region : detail.path("release_dates").path("results"))
            if (region.path("iso_3166_1").asText().equals("IN"))
              for (var release : region.path("release_dates")) {
                int type = release.path("type").asInt();
                if (type != 2 && type != 3) continue;
                var d = LocalDate.parse(release.path("release_date").asText().substring(0, 10));
                if (d.isBefore(today.minusDays(30)) || d.isAfter(today.plusDays(30))) continue;
                date = d;
                cert = release.path("certification").asText();
                break;
              }
          if (date == null) continue;
          var day = date;
          var rating = cert;
          tx.executeWithoutResult(status -> save(detail, lang, id, day, rating));
          count++;
          imported++;
        }
      }
      discovery.clear();
      return "Updated " + imported + " films";
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      return "Interrupted";
    } catch (IOException | RuntimeException ex) {
      return "Provider sync incomplete · retained local listings";
    }
  }

  private void save(JsonNode film, String lang, long id, LocalDate date, String cert) {
    db.execute("select pg_advisory_xact_lock(713021)");
    String title = film.path("title").asText(), key = "tmdb:" + id;
    var matches =
        db.queryForList(
            """
select m.event_id from movies m join events e on e.id=m.event_id join movie_languages l on l.event_id=m.event_id
where provider_id=? or (provider_id like 'wiki:%' and lower(e.name)=lower(?) and m.released=? and l.language=?)
order by (provider_id=?) desc limit 1
""",
            Long.class, key, title, date, lang, key);
    String overview = film.path("overview").asText("");
    long event =
        matches.isEmpty()
            ? db.queryForObject(
                "insert into events(name,description,kind) values(?,?,'MOVIE') returning id",
                Long.class,
                title,
                overview)
            : matches.getFirst();
    db.update("update events set description=? where id=?", overview, event);
    String director = null, trailer = null;
    for (var person : film.path("credits").path("crew"))
      if (person.path("job").asText().equals("Director")) director = person.path("name").asText();
    for (var v : film.path("videos").path("results"))
      if (v.path("type").asText().equals("Trailer")
          && v.path("site").asText().equals("YouTube")
          && v.path("key").asText().matches("[A-Za-z0-9_-]{11}"))
        trailer = "https://www.youtube.com/watch?v=" + v.path("key").asText();
    db.update(
        """
insert into movies(event_id,provider_id,original_title,released,runtime,genre,actors,director,certificate,poster,backdrop,trailer,source)
values(?,?,?,?,nullif(?,0),?,?,?,?,?,?,?,?) on conflict(event_id) do update set
provider_id=excluded.provider_id,released=excluded.released,genre=excluded.genre,runtime=excluded.runtime,
actors=excluded.actors,director=excluded.director,poster=excluded.poster,backdrop=excluded.backdrop,trailer=excluded.trailer,
certificate=excluded.certificate,source=excluded.source,updated_at=now()
""",
        event,
        key,
        film.path("original_title").asText(title),
        date,
        film.path("runtime").asInt(),
        names(film.path("genres"), 5),
        names(film.path("credits").path("cast"), 6),
        director,
        cert,
        art(film, "poster_path", "w500"),
        art(film, "backdrop_path", "w1280"),
        trailer,
        "https://www.themoviedb.org/movie/" + id);
    db.update("insert into movie_languages values(?,?) on conflict do nothing", event, lang);
  }
}
