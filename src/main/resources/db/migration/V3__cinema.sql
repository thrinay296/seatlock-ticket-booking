create table countries(code char(2) primary key,name text not null unique);
insert into countries values ('IN','India');
create table languages(code text primary key,name text unique not null);
insert into languages values ('te','Telugu'),('hi','Hindi'),('ta','Tamil'),('ml','Malayalam'),('kn','Kannada'),('en','English'),('mr','Marathi'),('bn','Bengali'),('pa','Punjabi'),('gu','Gujarati'),('or','Odia'),('as','Assamese'),('bho','Bhojpuri');
create table regions(id serial primary key,country char(2) not null references countries,name text unique not null,territory boolean not null,preferred text[] not null);
create table cities(id serial primary key,region_id int not null references regions,name text not null,lat numeric,lon numeric,unique(region_id,name));
alter table theatres drop constraint theatres_name_key,
 add column city_id int references cities, add column address text, add column lat numeric check(lat between -90 and 90),
 add column lon numeric check(lon between -180 and 180), add column chain text, add column source text unique,
 add column verified_on date,add column verified_formats text[],add column verified_screens int check(verified_screens>0),
 add unique(city_id,name,address);
create index city_venues on theatres(city_id);
create table movies(event_id bigint primary key references events on delete cascade, provider_id text not null unique,
 original_title text not null, released date, runtime int check(runtime>0),genre text,actors text,director text,certificate text,
 poster text,backdrop text,trailer text,source text not null,updated_at timestamptz not null default now());
create table movie_languages(event_id bigint references movies on delete cascade,language text references languages,primary key(event_id,language));
create table availability(city_id int references cities,event_id bigint references movies on delete cascade,primary key(city_id,event_id));
create table seat_categories(name text primary key,extra numeric(8,2) not null check(extra>=0));
insert into seat_categories values ('Standard',0),('Executive',40),('Premium',90),('Recliner',180);
alter table seats add column category text not null default 'Standard' references seat_categories,add column blocked boolean not null default false;
alter table screens add column generated boolean not null default false;
alter table shows add column language text references languages, add column format text not null default '2D',
 add column duration int not null default 150 check(duration between 1 and 600), add column ends timestamptz;
update shows set ends=starts+interval '170 minutes';
create function screening_end() returns trigger language plpgsql as $$
begin
 new.ends:=new.starts+make_interval(mins=>new.duration+20);
 return new;
end $$;
create trigger set_end before insert or update on shows for each row execute function screening_end();
alter table shows alter column ends set not null;
create extension if not exists btree_gist;
alter table shows add constraint no_overlap exclude using gist (screen_id with =,tstzrange(starts,ends,'[)') with &&);
create index show_event_time on shows(event_id,starts);
alter table payments add column method text not null default 'UPI' check(method in ('UPI','CARD'));
create function notify_seats() returns trigger language plpgsql as $$
begin
 perform pg_notify('seat_changes',new.show_id::text);
 return new;
end $$;
create trigger notify_after_hold after insert or update of status on reservations for each row execute function notify_seats();
create table booking_conflicts(id bigserial primary key,occurred timestamptz not null default now());
create index conflict_time on booking_conflicts(occurred);
