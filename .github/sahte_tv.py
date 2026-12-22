import ssl,socket,threading,hashlib,datetime,os
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import rsa
k=rsa.generate_private_key(public_exponent=65537,key_size=2048)
n=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,"tv")]);t=datetime.datetime(2025,1,1)
c=x509.CertificateBuilder().subject_name(n).issuer_name(n).public_key(k.public_key()).serial_number(5).not_valid_before(t).not_valid_after(t.replace(year=2040)).sign(k,hashes.SHA256())
open('/tmp/s.pem','wb').write(k.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption())+c.public_bytes(serialization.Encoding.PEM))
def vi(v):
    o=b''
    while v>127:o+=bytes([v&127|128]);v>>=7
    return o+bytes([v])
def I(f,v):return vi(f<<3)+vi(v)
def B(f,b):return vi(f<<3|2)+vi(len(b))+b
def dec(b):
    i=0;r=[]
    def rv():
        nonlocal i;x=s=0
        while 1:
            y=b[i];i+=1;x|=(y&127)<<s;s+=7
            if y<128:return x
    while i<len(b):
        t=rv()
        if t&7==0:r.append((t>>3,rv()))
        else:
            l=rv();r.append((t>>3,b[i:i+l]));i+=l
    return r
def rd(s):
    x=sh=0
    while 1:
        y=s.recv(1)
        if not y:return None
        x|=(y[0]&127)<<sh;sh+=7
        if y[0]<128:break
    b=b''
    while len(b)<x:b+=s.recv(x-len(b))
    return dec(b)
def snd(s,b):s.sendall(vi(len(b))+b)
def srv(port):
    # istemci sertifikasını al: CERT_REQUIRED + istemci kendi CA'sı
    ls=socket.socket();ls.setsockopt(1,2,1);ls.bind(('0.0.0.0',port));ls.listen();return ls
from OpenSSL import SSL
class W:
    def __init__(q,s):
        cx=SSL.Context(SSL.TLS_SERVER_METHOD);cx.use_privatekey_file('/tmp/s.pem');cx.use_certificate_file('/tmp/s.pem')
        cx.set_verify(SSL.VERIFY_PEER|SSL.VERIFY_FAIL_IF_NO_PEER_CERT,lambda *a:True)
        q.c=SSL.Connection(cx,s);q.c.set_accept_state();q.c.do_handshake()
    def recv(q,n):
        try:return q.c.recv(n)
        except SSL.Error:return b''
    def sendall(q,b):q.c.sendall(b)
    def getpeercert(q,_):return q.c.get_peer_certificate().to_cryptography().public_bytes(serialization.Encoding.DER)
wrap=W
def pair():
    ls=srv(6467)
    while 1:
        s=wrap(ls.accept()[0]);cc=x509.load_der_x509_certificate(s.getpeercert(True)).public_key().public_numbers();sn=k.public_key().public_numbers()
        h=lambda v:v.to_bytes((v.bit_length()+7)//8,'big')
        lo=os.urandom(2);d=hashlib.sha256(h(cc.n)+h(cc.e)+h(sn.n)+h(sn.e)+lo).digest();code=(d[:1]+lo).hex().upper()
        ok=I(1,2)+I(2,200)
        while 1:
            try:m=rd(s)
            except Exception:break
            if not m:break
            print('pair',m,flush=True);f=dict(m)
            if 10 in f:snd(s,ok+B(11,B(1,b'tv')))
            elif 20 in f:snd(s,ok+B(20,B(2,I(1,3)+I(2,6))+I(3,2)))
            elif 30 in f:open('/tmp/code','w').write(code);snd(s,ok+B(31,b''))
            elif 40 in f:snd(s,ok+B(41,B(1,d)) if dec(f[40])[0][1]==d else I(1,2)+I(2,402))
threading.Thread(target=pair,daemon=True).start()
ls=srv(6466)
while 1:
    try:
        s=wrap(ls.accept()[0]);print('BAGLANDI')
        snd(s,B(1,I(1,639)+B(2,B(1,b'TV')+B(2,b'x'))));print(rd(s));snd(s,B(2,b''));print(rd(s))
        snd(s,B(20,B(1,I(1,7)+B(12,b'com.trt.ornek'))+B(2,I(1,9))));snd(s,B(50,I(6,100)+I(7,30)));snd(s,B(40,I(1,1)))
        def ping(s=s):
            import time
            try:
                while 1:snd(s,B(8,I(1,5)));time.sleep(5)
            except Exception:pass
        threading.Thread(target=ping,daemon=True).start()
        while 1:
            m=rd(s)
            if not m:break
            if m[0][0]!=9:print('TUS',m)
    except Exception as e:print('hata',e)
