do $$ begin
if '${demo}'::boolean then
 insert into events(name,description,kind) values
 ('Last Light','A lighthouse keeper follows a signal across a sea that has gone silent. • 112 min','MOVIE'),
 ('Blue Hour','An evening of improvised jazz for piano, bass and drums. • 90 min','EVENT'),
 ('The Long Way','Two sisters, one borrowed car and a map of the Western Ghats. • 104 min','MOVIE');
 insert into theatres(name) values ('Meridian Arts Centre');
 insert into screens(theatre_id,name) values (1,'Hall A');
 insert into seats(screen_id,label) select 1,chr(65+i/12)||lpad((i%12+1)::text,2,'0') from generate_series(0,95) i;
 insert into shows(event_id,screen_id,starts,price)
 select 1+i%3,1,date_trunc('day',now())+interval '13 hours'+i*interval '1 day',250+50*(i%3) from generate_series(1,30)i;
 insert into inventory(show_id,seat_id,screen_id) select s.id,t.id,s.screen_id from shows s join seats t using(screen_id);
end if;
end $$;
