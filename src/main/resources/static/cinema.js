let cities=[],city,films=[],disconnect=()=>{};
const findEl=id=>document.getElementById(id);
const localDay=t=>new Date(t).toLocaleDateString('en-IN',{timeZone:'Asia/Kolkata',weekday:'short',day:'numeric',month:'short'});
const disclosure='<p class="muted">Demo only · Simulated screens, shows, availability, prices and payments. All times IST.</p>';
function chooseCity(){
 page('<p class="eyebrow">India / Choose your city</p><h1>Where are you watching?</h1><input type=search id=search placeholder="Search city, state or union territory" aria-label="Search city"><section id=places></section>');
 const draw=()=>{
 const list=cities.filter(c=>(c.name+' '+c.region).toLowerCase().includes(findEl('search').value.toLowerCase().trim()));
 const group=(title,items)=>'<h3>'+esc(title)+'</h3><div class=row>'+items.map(c=>btn('pick:'+c.id,esc(c.name)+' · '+c.venues,'pill')).join('')+'</div>';
 findEl('places').innerHTML=list.length?(list.length===cities.length?group('Popular cities · mapped cinemas',list.filter(c=>['Vijayawada','Hyderabad','Mumbai','Delhi','Bengaluru','Chennai','Kolkata','Pune'].includes(c.name))):'')+Object.entries(Object.groupBy(list,c=>c.region)).map(([region,items])=>group(region,items)).join(''):'No matching city.';
 };findEl('search').oninput=draw;draw();
}
function artwork(m){
 const art=poster(m);
 return m.poster?'<div class=art>'+art+'<img loading=lazy alt="'+esc(m.name)+'" src="'+esc(m.poster)+'"></div>':art
}
document.addEventListener('error',e=>{if(e.target.matches?.('.art img'))e.target.remove()},true);
const dropdown=(label,values)=>'<select aria-label="'+esc(label)+'"><option value="">'+esc(label)+'</option>'+[...new Set(values.filter(Boolean))].map(v=>'<option>'+esc(v)+'</option>').join('')+'</select>';
async function home(){
 resume=null;
 if(!cities.length)cities=await api('catalog/cities');
 city=cities.find(c=>c.id==localStorage.city);
 if(!city)return chooseCity();
 films=await api('catalog/movies?city='+city.id);
 const featured=films.find(m=>!m.upcoming&&m.scheduled)||films[0];
 page(`<div class=bar>${btn('city','⌖ '+esc(city.name)+' ▾','outline')}<div class=row>${btn('venues','Cinemas ('+city.venues+')','plain')}${btn('filter:All','Classic demo & events','plain')}</div></div>
 ${disclosure}${featured?`<section class=spot><small>IN FOCUS &nbsp; / &nbsp; ${esc(featured.languages)}</small><h1>${esc(featured.name)}</h1>${btn('film:'+featured.event,'Explore film →')}</section>`:''}
 <h2>Movies in ${esc(city.name)}</h2>
 <div class=filters><input id=query type=search aria-label="Search films" placeholder="Title, director or cast">${dropdown('All languages',films.flatMap(m=>m.languages.split(', ')))}${dropdown('All releases',['With shows','Coming soon','Regional'])}</div><div class=grid id=cards></div>`);
 if(featured?.backdrop)main.querySelector('.spot').style.background='linear-gradient(90deg,#062d30,transparent),url("'+featured.backdrop+'") center/cover';
 const [q,lang,status]=main.querySelectorAll('.filters>*');
 function draw(){
 const list=films.filter(m=>[m.name,m.director,m.actors].join(' ').toLowerCase().includes(q.value.trim().toLowerCase())&&m.languages.includes(lang.value)&&(!status.value||[false,m.scheduled,m.upcoming,m.regional][status.selectedIndex]));
 findEl('cards').innerHTML=list.map(m=>`<article>${artwork(m)}<small>${esc(m.languages)}</small><h3>${esc(m.name)}</h3><p>${m.upcoming?'Upcoming':m.scheduled?'Demo shows':'Listing only'} · ${esc(m.released)}</p>${btn('film:'+m.event,m.scheduled?'View showtimes →':'Film details','outline')}</article>`).join('')||(city.venues?'No films match those filters.':'No mapped cinemas here yet. Choose another city to book.');
 }
 for(const el of [q,lang,status])el.oninput=draw;draw();
}
async function venues(){
 const list=await api('catalog/venues?city='+city.id);
 page(btn('home','← Movies','plain')+'<h1>'+esc(city.name)+'</h1><p>Community map records. Locations may be approximate. Operating status unconfirmed.</p><input id=query placeholder="Find a cinema" aria-label="Find a cinema"><div id=results></div>');
 const draw=()=>findEl('results').innerHTML=list.filter(v=>v.name.toLowerCase().includes(findEl('query').value.toLowerCase())).map(v=>`<div class=entry><strong>${esc(v.name)}</strong> · ${esc(v.address||'Address unavailable')} ${v.source?'<a href="'+esc(v.source)+'">Map record</a>':''}</div>`).join('')||'No matching cinemas.';
 findEl('query').oninput=draw;draw()
}
async function film(id,offset=0){
 const m=films.find(x=>x.event==id);
 shows=await api('catalog/times?city='+city.id+'&event='+id+'&offset='+offset);
 page(`${btn('home','← Movies','plain')}<div class=feature>${artwork(m)}<section><small>${esc(m.languages)}</small><h1>${esc(m.name)}</h1>
 <p>${[m.released,m.runtime&&m.runtime+' min',m.genre,m.certificate].filter(Boolean).map(esc).join(' · ')}</p>
 <p>${esc(m.description)}</p><p>Director · ${esc(m.director||'Unavailable')}</p><p>Cast · ${esc(m.actors||'Unavailable')}</p><a href="${esc(m.source)}">Listing source</a> ${m.trailer?'<a href="'+esc(m.trailer)+'">Watch trailer</a>':''}</section></div>
 <h2>Showtimes in ${esc(city.name)}</h2>${disclosure}
 <div class=filters>${dropdown('All days',shows.map(s=>localDay(s.starts)))}${dropdown('All cinemas',shows.map(s=>s.theatre))}${dropdown('All formats',shows.map(s=>s.format))}</div>
 <section id=times></section>${offset?btn('more:'+id+':'+(offset-150),'Previous shows'):''} ${shows.length===150?btn('more:'+id+':'+(offset+150),'More shows'):''}`);
 const [day,theatre,format]=main.querySelectorAll('.filters select');
 function draw(){
 findEl('times').innerHTML=shows.filter(s=>(!day.value||localDay(s.starts)===day.value)&&(!theatre.value||s.theatre===theatre.value)&&(!format.value||s.format===format.value)).map(s=>`<div class="entry bar"><div><strong>${esc(s.theatre)}</strong> · ${esc(s.screen)}<br>${when(s.starts)} · ${esc(s.language||m.languages)} · ${esc(s.format)}</div>${s.remaining?btn('map:'+s.id,s.remaining+' left · from '+money(s.price),'outline'):'Sold out'}</div>`).join('')||'No matching shows on this page.';
 }for(const el of [day,theatre,format])el.onchange=draw;draw();
}

async function seatMap(id){
 show=shows.find(s=>s.id==id);chosen=[];
 page(btn((show.language?'film:':'details:')+show.event,'← Showtimes','plain')+'<h1>'+esc(show.name)+'</h1><p>'+esc(show.theatre)+' · '+esc(show.screen)+' · '+when(show.starts)+'</p>'+disclosure+
 '<div class=split><div><div class="screen eyebrow">Screen</div><div class=map>Loading seats…</div><p id=live>Connecting…</p><p>Mint · Available / Green · Selected / Amber · Held / Grey · Booked / × · Blocked</p></div><aside class=panel><h2>Your seats</h2><p id=selection>Choose up to 10 seats.</p><h3 id=total>₹0.00</h3>'+btn('reserve','Reserve seats')+' '+btn('map:'+id,'Refresh','plain')+'</aside></div>');
 let socket,retry,closed=false,version=0;
 async function reload(){
 const seq=++version;
 try{
 const rows=await api('catalog/shows/'+id+'/seats');
 if(closed||seq!==version)return;
 const selected=chosen.map(b=>b.dataset.go);
 let last='';
 main.querySelector('.map').innerHTML=Object.values(Object.groupBy(rows,s=>s.label[0])).map(row=>{
 const category=last===row[0].category?'':'<small>'+esc(row[0].category)+' · '+money(row[0].price)+'</small>';last=row[0].category;
 return category+'<div class=seats>'+row.map(s=>{
 const active=s.status==='AVAILABLE'&&selected.includes('seat:'+s.id);
 return '<button data-go="seat:'+s.id+'" data-price="'+s.price+'" title="'+s.status+'" aria-pressed="'+active+'" class="'+(active?'selected':s.status)+'" '+(s.status==='AVAILABLE'?'':'disabled')+'>'+(s.status==='BLOCKED'?'×':esc(s.label))+'</button>';
 }).join('')+'</div>'
 }).join('')||'No seats available.';
 chosen=[...main.querySelectorAll('.selected')];
 if(chosen.length<selected.length)message('Availability changed. Check your selection.');
 findEl('selection').textContent=chosen.map(b=>b.textContent).join(', ')||'Choose up to 10 seats.';
 findEl('total').textContent=money(chosen.reduce((n,b)=>n+Number(b.dataset.price),0));
 }catch(e){if(!closed)findEl('live').textContent='Unable to refresh · retrying'}
 }
 function connect(){
 socket=new WebSocket(location.origin.replace(/^http/,'ws')+'/live','v12.stomp');
 socket.onopen=()=>socket.send('CONNECT\naccept-version:1.2\nhost:'+location.host+'\nheart-beat:0,0\n\n\0');
 socket.onmessage=e=>{
 if(closed)return;
 if(e.data.startsWith('CONNECTED')){
 socket.send('SUBSCRIBE\nid:seats\ndestination:/topic/shows/'+id+'\n\n\0');
 findEl('live').textContent='● Live seat updates';reload()
 }else if(e.data.startsWith('MESSAGE'))reload()
 };
 socket.onclose=()=>{if(!closed){findEl('live').textContent='Reconnecting · checking every 15s';retry=setTimeout(connect,2500)}};
 }
 disconnect=()=>{closed=true;clearTimeout(retry);socket?.close();disconnect=()=>{}};
 timer=setInterval(reload,15000);connect();await reload();
}
function dashboard(stats){
 return '<div class=metrics>'+Object.entries(stats).map(([k,v])=>'<div><small>'+esc(k)+'</small><br><strong>'+(Array.isArray(v)?v.map(r=>Object.values(r).map(esc).join(' · ')).join('<br>')||'—':esc(v))+'</strong></div>').join('')+'</div>'+btn('sync','Refresh demo catalogue')
}
async function ticketQR(id,b){
 const res=await fetch('/api/tickets/'+id+'/qr',{headers:{Authorization:'Bearer '+session.token}});
 if(!res.ok)throw Error('Ticket unavailable');
 const img=new Image();img.alt='Demo booking QR';img.src=URL.createObjectURL(await res.blob());img.onload=()=>URL.revokeObjectURL(img.src);b.replaceWith(img)
}
