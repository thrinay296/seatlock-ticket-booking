const main=document.querySelector('main'), links=document.querySelector('#links'), notice=document.querySelector('#notice');
let session,shows=[],chosen=[],show,hold,timer,toast,resume,busy=false;
const esc=value=>String(value).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');
const when=value=>new Date(value).toLocaleString('en-IN',{dateStyle:'medium',timeStyle:'short'});
const money=n=>'₹'+Number(n).toFixed(2);
const btn=(go,label,style='')=>`<button type="button" class="${style}" data-go="${go}">${label}</button>`;
function message(text){clearTimeout(toast);notice.textContent=text;toast=setTimeout(()=>notice.textContent='',5000)}
async function api(path,body,extra={},method=body?'POST':'GET'){
 const response=await fetch('/api/'+path,{method,headers:{'Content-Type':'application/json',...session&&{Authorization:'Bearer '+session.token},...extra},body:body&&JSON.stringify(body)});
 const data=await response.json().catch(()=>null);
 if(response.status===401&&session){session=null;auth();throw Error('Session expired. Sign in again.')}
 if(!response.ok)throw Error(data?.message||({401:'Check your email and password.',403:'Access denied.',429:'Too many requests. Try again in a minute.',400:'Check the fields and try again.'}[response.status]||'Request failed. Please retry.'));
 return data;
}
function page(html){
 clearInterval(timer);window.scrollTo(0,0);
 links.innerHTML=session?btn('history','My tickets','plain')+(session.role==='ADMIN'?btn('admin','Manage'):'')+btn('logout','Sign out','outline'):btn('login','Sign in','plain')+btn('register','Create account');
 main.innerHTML=html;
}
const poster=s=>`<div class="poster p${s.event%3}"><b>${esc(s.name)}</b></div>`;
async function home(filter='All'){
 resume=null;shows=await api('catalog/shows');
 const events=[...new Map(shows.filter(s=>filter==='All'||filter===s.kind).map(s=>[s.event,s])).values()];
 page(`<p class="eyebrow">Cinema & live events</p><div class="bar"><h1>Now showing</h1><div class="row">${['All','MOVIE','EVENT'].map((f,i)=>btn('filter:'+f,['All','Movies','Events'][i],'pill '+(f===filter?'active':''))).join('')}</div></div>
 <div class="grid">${events.map(s=>`<article>${poster(s)}<small>${s.kind}</small><h2>${esc(s.name)}</h2><p>${esc(s.description)}</p>${btn('details:'+s.event,'View showtimes →','outline')}</article>`).join('')||'No upcoming shows.'}</div>`);
}
function details(id){
 const times=shows.filter(s=>s.event==id),s=times[0];
 page(`${btn('home','← All events','plain')}<div class="grid"><article>${poster(s)}</article><article><small>${s.kind}</small><h1>${esc(s.name)}</h1><p>${esc(s.description)}</p><h3>Choose a show</h3>${times.map(t=>`<div class="bar entry"><div>${esc(t.theatre)} · ${esc(t.screen)}<br>${when(t.starts)}</div>${btn('map:'+t.id,money(t.price),'outline')}</div>`).join('')}</article></div>`)
}
function auth(create=false){
 page(`<h1>${create?'Create account':'Sign in'}</h1><form data-action="${create?'register':'login'}"><label>Email<input type="email" name="email" autocomplete="email" required></label><label>Password · 10–72 characters<input name="password" type="password" minlength="10" maxlength="72" required autocomplete="${create?'new':'current'}-password"></label><button>${create?'Register':'Sign in'}</button>${btn(create?'login':'register',create?'Already registered? Sign in':'Create an account','plain')}</form>`)
}
async function seatMap(id){
 show=shows.find(s=>s.id==id);chosen=[];
 const rows=Object.groupBy(await api('catalog/shows/'+id+'/seats'),s=>s.label[0]);
 page(`${btn('details:'+show.event,'← Showtimes','plain')}<h1>${esc(show.name)}</h1><p>${esc(show.theatre)} · ${esc(show.screen)} · ${when(show.starts)}</p>
 <div class="split"><div><div class="screen eyebrow">Screen / Stage</div><div class="map">${Object.values(rows).map(row=>`<div class="seats">${row.map(s=>`<button data-go="seat:${s.id}" aria-pressed="false" ${s.status==='AVAILABLE'?'':'disabled'}>${esc(s.label)}</button>`).join('')}</div>`).join('')||'No seats listed.'}</div><p class="muted">Mint · Available &nbsp; Green · Selected &nbsp; Grey · Taken</p></div>
 <aside class="panel"><h2>Your seats</h2><p id="selection">Choose up to 10 seats.</p><hr><h3 id="total">₹0.00</h3>${btn('reserve','Reserve seats')} ${btn('map:'+id,'Refresh','plain')}</aside></div>`)
}
function checkout(item){
 hold=item;
 page(`<h1>Review & pay</h1><div class="panel"><small>Time remaining</small><h2 id="clock"></h2><h3>${esc(item.name)} · ${esc(item.labels)}</h3><p>${when(item.starts)} · ${esc(item.theatre)} · ${esc(item.screen)}</p><h2>${money(item.price*item.labels.split(',').length)}</h2>
 <p>Simulated payment only. No money will move.</p><label>Payment scenario<select id="scenario"><option>SUCCESS</option><option>FAILURE</option><option>TIMEOUT</option></select></label><hr><div class="row">${btn('pay','Simulate payment')}${btn('cancel:'+item.id,'Release seats','outline')}</div></div>`);
 function tick(){const left=Math.max(0,Math.ceil((Date.parse(item.expires)-Date.now())/1000));document.querySelector('#clock').textContent=left?Math.floor(left/60)+':'+String(left%60).padStart(2,'0'):'Time elapsed · Check My tickets'}
 tick();timer=setInterval(tick,1000)
}
function tickets(items,admin=false){
 return items.map(t=>`<div class="panel"><small>${t.status}${t.cancelled?' · Refund simulated':''}</small><h3>${esc(t.name)} · ${esc(t.labels||'Released')}</h3><p>${esc(t.theatre)} · ${esc(t.screen)} · ${when(t.starts)} ${t.total?money(t.total):''}</p><p class="muted" style="overflow-wrap:anywhere">${t.id}</p>
 ${t.status==='RESERVED'&&!admin?btn('resume:'+t.id,'Continue payment'):''}
 ${['RESERVED','BOOKED'].includes(t.status)?btn((admin?'revoke:':'cancel:')+t.id,'Cancel','outline'):''}</div>`).join('')||'<p>No tickets yet.</p>'
}
async function historyPage(){page('<h1>My tickets</h1><p>Booked tickets can be cancelled more than one hour before the show.</p>'+tickets(await api('history')))}
function field(name,label,type='text',attrs=''){return `<label>${label}<input required name="${name}" type="${type}" ${attrs}></label>`}
function select(name,items){return `<label>${name}<select required name="${name}">${items.map(i=>`<option value="${i.id}">${esc(i.name)}</option>`).join('')}</select></label>`}
async function adminPage(){
 const resources=await api('admin/resources'), records=await api('admin/bookings');
 shows=await api('catalog/shows');
 const forms={events:field('name','Title')+field('description','Description')+select('kind',['MOVIE','EVENT'].map(id=>({id,name:id}))),theatres:field('name','Venue name'),screens:select('theatre',resources.theatres)+field('name','Screen name')+field('rows','Rows','number','min=1 max=26')+field('columns','Seats per row','number','min=1 max=50'),shows:select('event',resources.events)+select('screen',resources.screens)+field('starts','Local showtime','datetime-local')+field('price','Price (₹)','number','min=0.01 step=0.01')};
 page(`<h1>Venue desk</h1><p>${shows.length} upcoming shows · ${records.filter(r=>r.status==='BOOKED').length} booked in the latest ${records.length} records</p>
 ${Object.entries(forms).map(([type,fields])=>`<details class="panel"><summary>Manage ${type}</summary><form data-action="${type}">${fields}<button>Add</button></form>${(resources[type]||shows).map(i=>`<div class="bar entry">${esc(i.name)} ${i.capacity?i.capacity+' seats':''}${i.starts?when(i.starts):''}${btn('delete:'+type+':'+i.id,'Remove','outline')}</div>`).join('')||'Nothing listed.'}</details>`).join('')}<h2>Recent reservations</h2>${tickets(records,true)}`)
}
async function run(fn){
 if(busy)return;
 busy=true;notice.textContent='Loading…';clearTimeout(toast);
 try{await fn();if(notice.textContent==='Loading…')notice.textContent=''}
 catch(error){message(error.message)}finally{busy=false}
}
async function openHold(id){
 const item=(await api('history')).find(r=>r.id===id);
 if(item?.status!=='RESERVED')return historyPage();
 checkout(item)
}
document.addEventListener('click',e=>{
 const button=e.target.closest('[data-go]');if(!button)return;
 const [action,id,sub]=button.dataset.go.split(':');
 run(async()=>{
 switch(action){
 case 'home':return home();
 case 'filter':return home(id);
 case 'login':return auth();
 case 'register':return auth(true);
 case 'logout':session=null;return home();
 case 'details':return details(id);
 case 'map':return seatMap(id);
 case 'seat':{
 if(!button.classList.contains('selected')&&chosen.length>=10)throw Error('Maximum 10 seats.');
 button.setAttribute('aria-pressed',button.classList.toggle('selected'));
 chosen=[...document.querySelectorAll('.selected')];
 document.querySelector('#selection').textContent=chosen.map(b=>b.textContent).join(', ')||'Choose seats';
 document.querySelector('#total').textContent=money(chosen.length*show.price);break;}
 case 'reserve':{
 if(!chosen.length)throw Error('Select at least one seat.');
 if(!session){resume=show.id;return auth()}
 const result=await api('reservations',{show:show.id,seats:chosen.map(b=>Number(b.dataset.go.split(':')[1]))});
 return openHold(result.id);}
 case 'resume':return openHold(id);
 case 'pay':{
 const scenario=document.querySelector('#scenario').value;
 const result=await api('reservations/'+hold.id+'/confirm',{scenario},{'Idempotency-Key':crypto.randomUUID()});
 if(result.outcome!=='SUCCESS')throw Error('Simulated '+result.outcome.toLowerCase()+'. Retry while the hold is active.');
 await historyPage();message('Booking confirmed · simulated payment');break;}
 case 'history':return historyPage();
 case 'admin':return adminPage();
 case 'delete':if(confirm('Remove this unused record?')){await api('admin/'+id+'/'+sub,null,{},'DELETE');return adminPage()}break;
 case 'cancel':case 'revoke':
 if(confirm('Cancel this reservation or ticket? Any refund is simulated.')){
 await api((action==='cancel'?'reservations/':'admin/bookings/')+id+'/cancel',{});
 return action==='cancel'?historyPage():adminPage()}
 }
 })
});
document.addEventListener('submit',e=>{
 e.preventDefault();const form=e.target,action=form.dataset.action,data=Object.fromEntries(new FormData(form));
 run(async()=>{
 if(['register','login'].includes(action)){
 session=await api('auth/'+action,data);
 if(resume){const id=resume;resume=null;await seatMap(id);message('Signed in. Select your seats again.');return}
 return session.role==='ADMIN'?adminPage():home()
 }
 if(data.starts)data.starts=new Date(data.starts).toISOString();
 await api('admin/'+action,data);await adminPage();message('Saved')
 })
});
run(()=>home());
