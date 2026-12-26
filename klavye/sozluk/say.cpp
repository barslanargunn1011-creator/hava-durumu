// OpenSubtitles satırlarından Türkçe kelime, ikili ve üçlü sayımı.
// 1. geçiş: say kelime < metin > adaylar.txt
// 2. geçiş: say ngram kelimeler.txt cikti_onek < metin
#include <bits/stdc++.h>
using namespace std; typedef uint64_t u64; typedef uint32_t u32;
static bool harf(const string&s,size_t&i,string&o,bool&buyuk){ // bir harf okur, küçültüp ekler
  unsigned char c=s[i];
  if(c<128){ if(c>='a'&&c<='z'){o+=c;i++;return true;} if(c>='A'&&c<='Z'){buyuk=true; if(c=='I')o+="\xc4\xb1"; else o+=c+32; i++;return true;} return false;}
  if(i+1<s.size()){ string t=s.substr(i,2);
    static const unordered_map<string,pair<string,bool>> m={{"ç",{"ç",0}},{"Ç",{"ç",1}},{"ğ",{"ğ",0}},{"Ğ",{"ğ",1}},{"ı",{"ı",0}},{"İ",{"i",1}},{"ö",{"ö",0}},{"Ö",{"ö",1}},{"ş",{"ş",0}},{"Ş",{"ş",1}},{"ü",{"ü",0}},{"Ü",{"ü",1}},{"â",{"â",0}},{"Â",{"â",1}},{"î",{"î",0}},{"û",{"û",0}}};
    auto it=m.find(t); if(it!=m.end()){o+=it->second.first; buyuk|=it->second.second; i+=2; return true;} }
  return false;
}
template<class F> void bol(const string&s,F f){ // f(kelime) ; f("") = cümle sınırı
  size_t i=0; while(i<s.size()){ string w; bool b=false; while(i<s.size()&&harf(s,i,w,b)); 
    if(!w.empty()){ 
      if(i<s.size()&&(s[i]=='\''||(s[i]=='\xe2'&&s.compare(i,3,"\xe2\x80\x99")==0))){ f(w); f(""); // ek ayır: Ankara'da
        i+=s[i]=='\''?1:3; string x; while(i<s.size()&&harf(s,i,x,b)); continue; }
      f(w); }
    else { unsigned char c=s[i]; if(c!=' ') f(""); i++; while(i<s.size()&&((unsigned char)s[i]&0xC0)==0x80) i++; } }
  f("");
}
int main(int a,char**v){ ios::sync_with_stdio(false); string s; string k=v[1];
 if(k=="kelime"){ unordered_map<string,u32> m; m.reserve(1<<24); while(getline(cin,s)) bol(s,[&](const string&w){ if(!w.empty()&&w.size()<40) m[w]++; });
   vector<pair<u32,string>> x; for(auto&p:m) if(p.second>=12) x.push_back({p.second,p.first}); sort(x.rbegin(),x.rend()); for(auto&p:x) cout<<p.second<<' '<<p.first<<'\n'; return 0; }
 unordered_map<string,u32> id; vector<string> ad; { ifstream f(v[2]); string w; while(f>>w){ id[w]=ad.size(); ad.push_back(w);} }
 const u32 YOK=~0u; vector<u32> uni(ad.size()); unordered_map<u64,u32> bi,tri; bi.reserve(1<<25); tri.reserve(1<<26); long n=0;
 while(getline(cin,s)){ u32 p=YOK,q=YOK; bol(s,[&](const string&w){ if(w.empty()){p=q=YOK;return;} auto it=id.find(w); u32 c=it==id.end()?YOK:it->second;
     if(c!=YOK){ uni[c]++; if(p!=YOK){ bi[(u64)p<<21|c]++; if(q!=YOK) tri[(u64)q<<42|(u64)p<<21|c]++; } } q=p;p=c; });
   if(++n%8000000==0){ for(auto it=tri.begin();it!=tri.end();) if(it->second<2) it=tri.erase(it); else ++it; for(auto it=bi.begin();it!=bi.end();) if(it->second<2) it=bi.erase(it); else ++it; } }
 string o=v[3];
 auto yaz=[&](unordered_map<u64,u32>&m,int enaz,size_t enc,string dosya,bool uc){ unordered_map<u64,vector<pair<u32,u32>>> g; for(auto&x:m) if((int)x.second>=enaz) g[x.first>>21].push_back({x.second,(u32)(x.first&((1<<21)-1))});
   vector<pair<string,string>> sat; for(auto&x:g){ sort(x.second.rbegin(),x.second.rend()); double top; string key; if(uc){ auto it=bi.find(x.first); if(it==bi.end())continue; top=it->second; key=ad[x.first>>21]+" "+ad[x.first&((1<<21)-1)]+" "; } else { top=uni[x.first]; key=ad[x.first]+" "; }
     string r; size_t c=0; for(auto&e:x.second){ if(c++==enc)break; int w=(int)lround(-2*log(min(1.0,e.first/top))); w=max(1,min(w,40)); if(!r.empty())r+=' '; r+=ad[e.second]+"/"+to_string(w);} sat.push_back({key,r}); }
   sort(sat.begin(),sat.end()); ofstream f(dosya); for(auto&x:sat) f<<x.first<<x.second<<'\n'; };
 yaz(bi,25,30,o+"_bi.txt",false); yaz(tri,40,8,o+"_tri.txt",true);
}
