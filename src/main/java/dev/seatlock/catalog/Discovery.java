package dev.seatlock.catalog;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class Discovery {
  private final JdbcTemplate db;

  Discovery(JdbcTemplate db) {
    this.db = db;
  }

  private record Page(long created, List<Map<String, Object>> records) {}

  private final Map<Integer, Page> cache = new ConcurrentHashMap<>();

  void clear() {
    cache.clear();
  }

  List<Map<String, Object>> cities() {
    return db.queryForList(
        """
select c.id,c.name,c.lat,c.lon,r.name as region,r.territory,array_to_string(r.preferred,',') preferred,count(t.id) venues
from cities c join regions r on c.region_id=r.id left join theatres t on t.city_id=c.id
group by c.id,r.id order by r.name,c.name
""");
  }

  List<Map<String, Object>> movies(int city) {
    var page = cache.get(city);
    if (page != null && System.currentTimeMillis() - page.created < 60000) return page.records;
    var rows =
        db.queryForList(
            """
select e.id as event,e.name,e.description,e.kind,m.released,m.original_title,m.runtime,m.genre,m.actors,m.director,m.certificate,
m.poster,m.backdrop,m.trailer,m.source,m.provider_id,string_agg(l.name,', ' order by l.name) as languages,
exists(select from shows sh join screens sc on sc.id=sh.screen_id join theatres t on sc.theatre_id=t.id where t.city_id=? and sh.event_id=e.id and sh.starts>now()) scheduled,
bool_or(l.code=any(r.preferred)) regional,
m.released>(now() at time zone 'Asia/Kolkata')::date upcoming
from availability a join movies m on m.event_id=a.event_id join events e on e.id=m.event_id
join cities c on c.id=a.city_id join regions r on r.id=c.region_id
join movie_languages ml on ml.event_id=m.event_id join languages l on l.code=ml.language
where c.id=? group by e.id,m.event_id
order by scheduled desc,regional desc, m.released desc,e.name
""",
            city,
            city);
    if (!rows.isEmpty()) cache.put(city, new Page(System.currentTimeMillis(), rows));
    return rows;
  }

  List<Map<String, Object>> venues(int city) {
    return db.queryForList(
        "select id,name,address,lat,lon,source,verified_on,chain from theatres where city_id=?"
            + " order by name",
        city);
  }

  List<Map<String, Object>> times(int city, long event, int offset) {
    return db.queryForList(
        """
select s.id,s.event_id as event,s.price,s.starts,s.format,l.name as language,e.name,
t.name as theatre,t.address,t.id as venue,c.name as screen,
case when c.generated then greatest(0,96-greatest(1,s.demo_blocks)-case when s.demo_blocks<12 then 1 else 0 end)
else (select count(*) from seats a where a.screen_id=c.id and not a.blocked) end
- (select count(*) from inventory i where i.show_id=s.id and i.reservation_id is not null) remaining
from shows s join screens c on s.screen_id=c.id join theatres t on c.theatre_id=t.id
join events e on e.id=s.event_id left join languages l on s.language=l.code
where t.city_id=? and s.event_id=? and s.starts>now() order by s.starts,t.name,s.id limit 150 offset ?
""",
        city,
        event,
        Math.max(0, offset));
  }

  Map<String, Object> stats() {
    var out =
        db.queryForMap(
            """
select (select count(*) from movies) movies,(select count(*) from cities) cities,
(select count(*) from theatres where city_id is not null) theatres,(select count(*) from shows where starts>now()) shows,
(select count(*) from bookings) bookings,
(select count(*) from reservations where status='RESERVED' and expires>now()) active,
(select count(*) from reservations where status='EXPIRED') expired,
(select coalesce(sum(total),0) from bookings where cancelled is null) revenue,
(select count(*) from booking_conflicts) conflicts,
(select count(*) from reservations) reservations,(select count(*) from seats) seats,
(select count(*) from inventory) inventory,
(select count(*) from screens) screens,(select count(*) from payments) payments,
(select count(*) from regions) regions,
(select count(*) from languages) languages,
(select count(*) from theatres where source is not null) mapped,
(select count(distinct city_id) from theatres) covered,
(select count(*) from movies where poster is not null) posters
""");
    out.put(
        "popular",
        db.queryForList(
            "select e.name,count(*) tickets from bookings b join reservations r on b.id=r.id join"
                + " shows s on s.id=r.show_id join events e on e.id=s.event_id where b.cancelled is"
                + " null group by e.id order by tickets desc limit 5"));
    out.put(
        "peak",
        db.queryForList(
            "select extract(hour from created at time zone 'Asia/Kolkata') as local_hour,count(*)"
                + " purchases from bookings group by 1 order by purchases desc limit 3"));
    out.put(
        "occupancy",
        db.queryForList(
            """
select s.id,e.name,round(100.0*count(i.reservation_id) filter(where r.status='BOOKED')/nullif(count(*),0),1) as occupied_pct
from shows s join events e on e.id=s.event_id join seats a on a.screen_id=s.screen_id
left join inventory i on i.show_id=s.id and i.seat_id=a.id left join reservations r on r.id=i.reservation_id
where s.id in (select show_id from reservations where status='BOOKED' order by expires desc limit 50)
and not a.blocked and coalesce(a.ordinal,100)>s.demo_blocks group by s.id,e.name order by occupied_pct desc limit 5
"""));
    return out;
  }
}
