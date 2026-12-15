create table roles(name text primary key);
insert into roles values ('CUSTOMER'),('ADMIN');
create table accounts(
 id bigserial primary key, email text unique not null, hash text not null,
 role text not null references roles);
create table events(id bigserial primary key, name text not null, description text not null,
 kind text not null check(kind in ('MOVIE','EVENT')));
create table theatres(id bigserial primary key, name text unique not null);
create table screens(id bigserial primary key, theatre_id bigint not null references theatres,
 name text not null, unique(theatre_id,name));
create table seats(id bigserial primary key, screen_id bigint not null references screens,
 label text not null, unique(screen_id,label), unique(screen_id,id));
create table shows(id bigserial primary key, event_id bigint not null references events,
 screen_id bigint not null references screens, starts timestamptz not null,
 price numeric(10,2) not null check(price>0), unique(screen_id,starts),unique(screen_id,id));
create index upcoming on shows(starts);
create table reservations(id uuid primary key, owner_id bigint not null references accounts,
 show_id bigint not null references shows, expires timestamptz not null,
 status text not null check(status in ('RESERVED','EXPIRED','CANCELLED','BOOKED')),
 unique(show_id,id));
create index due on reservations(expires) where status='RESERVED';
create index history on reservations(owner_id,expires);
create table inventory(show_id bigint not null,seat_id bigint not null,screen_id bigint not null,
 reservation_id uuid, primary key(show_id,seat_id),
 foreign key(screen_id,show_id) references shows(screen_id,id),
 foreign key(screen_id,seat_id) references seats(screen_id,id),
 foreign key(show_id,reservation_id) references reservations(show_id,id));
create index holdings on inventory(reservation_id);
create table bookings(id uuid primary key references reservations, total numeric(12,2) not null check(total>0),
 created timestamptz not null default clock_timestamp(), cancelled timestamptz);
create table booking_items(booking_id uuid references bookings,seat_id bigint references seats,
 primary key(booking_id,seat_id));
create table payments(reservation_id uuid references reservations, request_key uuid,
 outcome text not null check(outcome in ('SUCCESS','FAILURE','TIMEOUT','REFUND')),
 created timestamptz not null default clock_timestamp(), primary key(reservation_id,request_key));
create unique index one_charge on payments(reservation_id,outcome) where outcome in ('SUCCESS','REFUND');
