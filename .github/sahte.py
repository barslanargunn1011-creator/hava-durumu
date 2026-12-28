import http.server,json,urllib.request,urllib.parse,datetime
K=[500]
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        u=urllib.parse.urlparse(s.path); q=dict(urllib.parse.parse_qsl(u.query)); print("ISTEK",u.path,{k:v for k,v in q.items() if k!='api_key'},'anahtar',q.get('api_key')=='deneme123',flush=True); kod=200
        if q.get('api_key')!='deneme123': kod=401; o={"success":False,"message":"x"}
        else:
            K[0]-=1
            if u.path.endswith('/matches'):
                l=[]
                j=json.load(urllib.request.urlopen(urllib.request.Request(f"https://beinsports.com.tr/api/livescore?d={q['date']}&s=0",headers={"User-Agent":"BurakMaclar/1.0"})))
                def gez(x):
                    if isinstance(x,dict):
                        if 'homeTeam' in x and 'awayTeam' in x: l.append(x)
                        for v in x.values(): gez(v)
                    elif isinstance(x,list):
                        for v in x: gez(v)
                gez(j); ms=[]
                for i,m in enumerate(l):
                    t=next((str(v) for k,v in m.items() if isinstance(v,str) and 'T' in v and v[:2]=='20'),''); ms.append({"id":f"lfa{i}","kickoff":t[11:16],"home":{"name":m['homeTeam'].get('name','')+" CF"},"away":{"name":m['awayTeam'].get('name','')}})
                print("ORNEK",ms[:2],flush=True); d={"date":q['date'],"matches":ms}
            elif u.path.endswith('/player_search'): d={'query':q['q'],'players':[{'id':'lfa-x','name':q['q'],'team':{'name':'Beşiktaş'}}]}
            elif u.path.endswith('/player'): d={'player_id':'lfa-x','birthdate':'','height':'190 cm','weight':'88 kg','foot':'Left','market_value':'32.000.000€'}
            else: d={"match_id":q['match_id'],"stats":[{"type":"possession","label":"Possession","home":"49","away":"51"},{"type":"shots","label":"Total Shots","home":"18","away":"4"},{"type":"shots_on_target","label":"Shots on Target","home":"7","away":"1"},{"type":"corners","label":"Corners","home":"8","away":"3"}],"tv_channels":["beIN SPORTS 1"]}
            o={"success":True,"credits_remaining":K[0],"data":d}
        b=json.dumps(o).encode(); s.send_response(kod); s.end_headers(); s.wfile.write(b)
    def log_message(s,*a): pass
http.server.ThreadingHTTPServer(('0.0.0.0',8099),H).serve_forever()
