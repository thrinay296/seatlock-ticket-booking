alter table shows add column demo_blocks smallint not null default 0 check(demo_blocks between 0 and 96);
alter table seats add column ordinal int;
create table sync_log(name text primary key,completed timestamptz not null default now());
create function refresh_schedule(days int) returns void language plpgsql as $$
begin
 if not pg_try_advisory_xact_lock(713021) then return; end if;
 insert into availability(city_id,event_id)
 select c.id,m.event_id from cities c join regions r on c.region_id=r.id
 cross join movies m join movie_languages ml on ml.event_id=m.event_id
 where (ml.language=any(r.preferred) or ml.language='en' or (ml.language='hi' and (c.id+m.event_id)%3=0)
 or (c.id*17+m.event_id)%17=c.id%17)
 and exists(select 1 from theatres t where t.city_id=c.id)
 on conflict do nothing;

 -- Build two fictional screens per mapped venue. Physical seats are shared across dates.
 insert into screens(theatre_id,name,generated)
 select t.id,'Demo '||n,true from theatres t cross join generate_series(1,2)n
 where t.source is not null on conflict do nothing;
 insert into seats(screen_id,label,category,blocked,ordinal)
 select s.id,chr(65+i/12)||lpad((i%12+1)::text,2,'0'),
 (array['Standard','Executive','Premium','Recliner'])[1+i/24],i in (0,11),i+1
 from screens s cross join generate_series(0,95)i
 where s.generated and not exists(select 1 from seats a where a.screen_id=s.id)
 on conflict do nothing;

 with dates as (select (now() at time zone 'Asia/Kolkata')::date+n as d from generate_series(0,days-1)n),
 options as (
 select a.city_id,d, array_agg(distinct m.event_id order by m.event_id) ids
 from availability a join movies m on a.event_id=m.event_id cross join dates
 where m.released<=d and coalesce(m.runtime,150)<=210 group by a.city_id,d),
 slots as (
 select s.id screen_id,o.d,h,(o.d+make_time(h,0,0)) at time zone 'Asia/Kolkata' start_at,
 o.ids[1+((s.id*7+extract(doy from o.d)::int*5+h/4)%cardinality(o.ids))::int] movie
 from screens s join theatres t on s.theatre_id=t.id join options o on t.city_id=o.city_id
 cross join (values(9),(13),(17),(21)) as hours(h) where s.generated)
 insert into shows(event_id,screen_id,starts,price,language,format,duration,demo_blocks)
 select movie,screen_id,start_at,120+case when extract(isodow from d)>=6 then 60 else 0 end+
 case when h>=17 then 40 else 0 end,
 (select language from movie_languages where event_id=movie order by language limit 1),
 case when screen_id%2=0 then 'Premium 2D' else '2D' end,coalesce(m.runtime,150),
 case (screen_id+h+extract(doy from d)::int)%37 when 0 then 96 when 1 then 88 when 2 then 70 else 0 end
 from slots join movies m on m.event_id=movie
 where start_at>now() and not exists(select 1 from shows x where x.screen_id=slots.screen_id and x.starts=slots.start_at)
 on conflict do nothing;
 delete from shows s using screens sc where sc.id=s.screen_id and sc.generated and s.starts<now()-interval '2 days'
 and not exists(select 1 from reservations r where r.show_id=s.id)
 and not exists(select 1 from inventory i where i.show_id=s.id);
 insert into sync_log(name) values('schedule') on conflict(name) do update set completed=now();
end $$;
