import json,sys
def coz(f):
    a=json.load(open(f)); memo={}
    def r(i):
        if not isinstance(i,int) or i<0: return None
        if i in memo: return memo[i]
        v=a[i]
        if isinstance(v,dict):
            o={}; memo[i]=o
            for k,x in v.items(): o[k]=r(x)
            return o
        if isinstance(v,list):
            if v and isinstance(v[0],str) and v[0] in('Reactive','ShallowReactive','Ref','ShallowRef','EmptyRef','NuxtError'): memo[i]=r(v[1]) if isinstance(v[1],int) else v[1]; return memo[i]
            if v and v[0]=='Set': return [r(x) for x in v[1:]]
            o=[]; memo[i]=o; o.extend(r(x) for x in v); return o
        memo[i]=v; return v
    return r(0)
def sh(o,p='',d=0):
    if d>6: return
    if isinstance(o,dict):
        for k,v in o.items():
            if isinstance(v,(dict,list)): sh(v,p+'.'+k[:60],d+1)
            else: print(p+'.'+k[:60],'=',str(v)[:90])
    elif isinstance(o,list):
        print(p,f'[{len(o)}]'); o and sh(o[0],p+'[]',d+1)
if __name__=='__main__':
    for f in sys.argv[1:]: print('=====',f); sh(coz(f))
