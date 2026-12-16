"""Run against an isolated, locally seeded database only. Creates permanent test fixtures."""
import csv, json, math, os, statistics, subprocess, sys, uuid
from pathlib import Path
from urllib.request import Request, urlopen

def sql(statement):
    return subprocess.check_output(['psql','-XAtq','-v','ON_ERROR_STOP=1','-h','127.0.0.1',
        '-p',os.environ['PGPORT'],'-U',os.environ['PGUSER'],'-d',os.environ['PGDATABASE'],'-c',statement],text=True).strip()

def run():
    assert os.environ.get('LOCAL_BENCHMARK') == 'yes'
    email = uuid.uuid4().hex+'@example.test'
    payload = json.dumps(dict(email=email,password=uuid.uuid4().hex)).encode()
    req = Request('http://127.0.0.1:18322/api/auth/register',payload,{'Content-Type':'application/json'})
    os.environ['SEAT_TOKEN'] = json.load(urlopen(req))['token']
    screen=int(sql(f"insert into screens(theatre_id,name) values(1,'Benchmark {uuid.uuid4()}') returning id"))
    sql(f"insert into seats(screen_id,label) select {screen},'T'||i from generate_series(1,1000)i")
    first=int(sql(f"select min(id) from seats where screen_id={screen}"))
    path=Path(os.environ['JMETER_HOME'])/'bin'/'ApacheJMeter.jar'
    print('mode,users,success,conflicts,unexpected,seconds,rps,avg_ms,p95_ms,p99_ms,held,bookings',flush=True)
    slot=90
    for n in map(int,sys.argv[1:] or [10,50,100,500,1000]):
        for mode in os.getenv('MODES','hot spread overlap browse').split():
            city=sql("select id from cities where name='Hyderabad' limit 1")
            slot+=1
            show=int(sql(f"insert into shows(event_id,screen_id,starts,price) values(1,{screen},clock_timestamp()+interval '{slot} days',100) returning id"))

            file=f'{mode}-{show}.jtl'
            with open('jmeter-output.log','a') as log:
                subprocess.run(['java','-Xmx512m','-Xss512k','-jar',str(path),'-n','-t',f'load/{mode}.jmx',
                    '-Jramp='+os.environ.get('RAMP','1'),f'-Jcity={city}',f'-Jusers={n}',f'-Jshow={show}',f'-Jfirst={first}','-l',file],stdout=log,stderr=log,check=True,timeout=90)
            with open(file) as f: rows=list(csv.DictReader(f))
            codes=[r['responseCode'] for r in rows]
            wins=codes.count('200')
            conflicts=codes.count('409') if mode in ['hot','overlap'] else 0
            ms=sorted(int(r['elapsed']) for r in rows)
            duration=(max(int(r['timeStamp'])+int(r['elapsed']) for r in rows)-min(int(r['timeStamp']) for r in rows))/1000
            held=int(sql(f"select count(*) from inventory i join reservations r on r.id=i.reservation_id where i.show_id={show} and r.status='RESERVED'"))
            booked=int(sql(f"select count(*) from bookings b join reservations r on b.id=r.id where r.show_id={show}"))
            print(mode,n,wins,conflicts,n-wins-conflicts,duration,round(len(rows)/duration,2),round(statistics.mean(ms),2),
                ms[math.ceil(.95*len(ms))-1],ms[math.ceil(.99*len(ms))-1],held,booked,sep=',',flush=True)
            assert held==(0 if mode=='browse' else wins*2 if mode=='overlap' else wins) and booked==0 and (mode!='hot' or wins<=1)
            if len(rows)!=n or wins+conflicts!=n: print('Incomplete workload',mode,n,file=sys.stderr)
if __name__=='__main__': run()
