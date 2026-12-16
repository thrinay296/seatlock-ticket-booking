insert into regions(country,name,territory,preferred)
select distinct 'IN',region,territory,preferred from jsonb_to_recordset(?::jsonb) x(region text,territory boolean,preferred text[]) on conflict do nothing;
insert into cities(region_id,name,lat,lon)
select r.id,x.name,x.lat,x.lon from jsonb_to_recordset(?::jsonb) x(region text,name text,lat numeric,lon numeric)
join regions r on x.region=r.name on conflict(region_id,name) do update set lat=excluded.lat,lon=excluded.lon;
insert into theatres(city_id,name,address,lat,lon,chain,source,verified_on,verified_screens)
select c.id,x.name,x.address,x.lat,x.lon,x.chain,x.source,x.verified,x.screens
from jsonb_to_recordset(?::jsonb) x(city text,name text,address text,lat numeric,lon numeric,chain text,source text,verified date,screens int)
join cities c on c.name=x.city
on conflict(source) do update set name=excluded.name,address=excluded.address,lat=excluded.lat,lon=excluded.lon,chain=excluded.chain,verified_on=excluded.verified_on;
with incoming as materialized (
 select title,language,date,director,actors,source,nextval('events_id_seq') id
 from jsonb_to_recordset(?::jsonb) x(title text,language text,date date,director text,actors text,source text)
 where not exists(select 1 from movies m where m.original_title=x.title and m.released=x.date)),
 added as (insert into events(id,name,description,kind) select id,title,'','MOVIE' from incoming returning id),
 metadata as (insert into movies(event_id,provider_id,original_title,released,director,actors,source)
 select i.id,'wiki:'||i.language||':'||i.title,i.title,i.date,i.director,i.actors,i.source
 from incoming i join added a on i.id=a.id returning event_id)
insert into movie_languages select m.event_id,l.code from metadata m join incoming i on m.event_id=i.id join languages l on i.language=l.name;
