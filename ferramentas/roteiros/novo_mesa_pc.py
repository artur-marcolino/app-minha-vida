"""O que novo_mesa.pc.sh faz com o programa aberto. Mouse e teclado por xdotool; o nome e o lugar das coisas, pelo condutor. MV_SO=fotos ou gestos escolhe uma parte.
MV_CONDUTOR=1: no Windows do Artur, por ferramentas/pc/mesa.py. O mouse e as teclas entram pelo condutor, dentro do programa: o mouse e a tela dele ficam como estão."""
import json,os,socket,subprocess,sys,time,urllib.request
X,TAM,F,C,D,TEMA=(os.environ[k] for k in ('X','TAM','F','C','D','TEMA')); L,A=map(int,TAM.split('x')); PID=sys.argv[1]; W=bool(os.environ.get('MV_CONDUTOR')); so=os.environ.get('MV_SO',''); tema=TEMA.lower(); certos=0; falhas=[]
FF=sorted(__import__('glob').glob(os.path.expanduser('~/.hermes/tools/ffmpeg-*/bin/ffmpeg')))[-1]
onde=[0,0]; shift=False; VK={'Return':'enter','Escape':'ESCAPE'}
def no_condutor(a):
    global shift; q,r=a[0],a[1:]
    def manda(l): v=c(l); assert v.strip()=='ok',(l,v)
    if q=='mousemove': onde[:]=r; manda(f'mover {r[0]} {r[1]}')
    elif q=='mousedown': manda(f'apertar {onde[0]} {onde[1]}')
    elif q=='mouseup': manda(f'soltar {onde[0]} {onde[1]}')
    elif q=='click': p=f'{onde[0]} {onde[1]}'; [manda(l) for l in ({1:[f'comshift {p}'] if shift else [f'apertar {p}',f'soltar {p}'],3:[f'direito {p}'],4:[f'rolar {p} -1'],5:[f'rolar {p} 1']}[r[0]])]
    elif q in ('keydown','keyup'): shift=q=='keydown'
    elif q=='key': manda('tecla '+VK.get(r[-1],r[-1]))
    elif q=='type': manda('escrever '+r[-1])
def x(*a):
    if W: return no_condutor(a)
    subprocess.run([X+'/bin/xdotool',*map(str,a)],check=True)
def c(l):
    k=socket.create_connection(('127.0.0.1',int(D)),10); k.settimeout(40); k.sendall((l+'\n').encode()); b=b''
    while (p:=k.recv(65536)): b+=p
    return b.decode()
def textos(): return [(tuple(map(int,a.split(','))),n) for a,_,n in (l.split('\t') for l in c('textos').split('\n') if l.count('\t')==2)]
def acha(t,k=0,de=0,ate=99999): l=[(r,n) for r,n in textos() if t in n and r[2]>4 and r[3]>4 and r[0]>=de and r[0]<=ate]; return l[k] if len(l)>abs(k)-(k<0) else None
def espera(f,q=12):
    fim=time.time()+q
    while time.time()<fim:
        try:
            r=f()
            if r: return r
        except Exception: pass
        time.sleep(.3)
def ok(v,n):
    global certos
    if v: certos+=1; print('ok   ',f'{TAM} {tema}:',n,flush=True)
    else: falhas.append(n); print('FALHA',f'{TAM} {tema}:',n,flush=True); foto(f'falha-{len(falhas)}')
    return bool(v)
def foto(n):
    if W: print('foto',n,c(f'foto {F}\\{n}-{tema}.png').strip()[:40]); return
    x('mousemove',L-3,A-3); time.sleep(.5); subprocess.run([FF,'-loglevel','error','-y','-f','x11grab','-draw_mouse','0','-video_size',TAM,'-i',os.environ['DISPLAY'],'-frames:v','1',f'{F}/{n}-{tema}.png'],check=True)
def meio(r): a=r[0] if isinstance(r[0],tuple) else r; return a[0]+a[2]//2,a[1]+a[3]//2
def clica(p,b=1,tecla=None):
    x('mousemove',*p); time.sleep(.15)
    if tecla: x('keydown',tecla)
    x('click',b); 
    if tecla: x('keyup',tecla)
    time.sleep(.75)
def leva(a,b,solta=True):
    x('mousemove',*a); time.sleep(.15); x('mousedown',1)
    for i in range(1,15): x('mousemove',a[0]+(b[0]-a[0])*i//14,a[1]+(b[1]-a[1])*i//14); time.sleep(.03)
    time.sleep(.5)
    if solta: x('mouseup',1); time.sleep(.9)
def te(k): x('key','--clearmodifiers',k); time.sleep(.6)
def escreve(t): x('type','--delay','25',t); time.sleep(.5)
def http(u): return json.load(urllib.request.urlopen(f'http://127.0.0.1:{C}{u}',timeout=20))
def cena(n,chega=0,muitas=0): r=http(f'/cena?nome={n}&chega={chega}&muitas={muitas}'); return r
def peca(n): return espera(lambda: next((t for t in textos() if t[1].startswith('Peça ') and n in t[1]),None),6)
def alta(n): p=peca(n); return p and p[0][3]>150
def mem():
    if W: return 0
    s=open(f'/proc/{PID}/status').read(); return int(s.split('VmRSS:')[1].split()[0])//1024
def filhos(p):
    r=[p]
    for q in subprocess.run(['pgrep','-P',p],capture_output=True,text=True).stdout.split(): r+=filhos(q)
    return r
def peso(q):
    try: return int(open(f'/proc/{q}/status').read().split('VmRSS:')[1].split()[0])
    except (OSError,IndexError): return 0
PID=PID if W else max(filhos(PID),key=peso)

if espera(lambda: acha('Entrar com o Google'),6): clica(meio(acha('Entrar com o Google')))
r=cena('cheia',0,20); ok(espera(lambda: peca('Gasto desta semana'),40),'abre na Mesa, com as peças'); time.sleep(3); antes=mem()
ok(r['pecas']>60 and r['falas']==40,f"quantidade de verdade: {r['pecas']} peças e {r['falas']} respostas")
if so!='gestos':
    def cenas(n,nome,chega=0,f=None): cena(n,chega); time.sleep(10.5); f and f(); foto(nome)
    cenas('cheia','1-cheia',1); cenas('cheia','3-peca',0,lambda: (te('Escape'),te('Escape'),clica(meio(peca('Gasto desta semana'))))); te('Escape'); x('mousemove',L//2,A//2); [x('click',5) for _ in range(40)]; time.sleep(1); cenas('resumo','13-resumo'); cenas('calma','9-calma'); cenas('vazia','10-vazia')
    cena('cheia',0,20); time.sleep(10.5)
if so!='fotos':
    for n in ('Gasto desta semana','3 áudios de Jogo','Revisão do carro'):
        p=meio(peca(n)); clica(p); a=alta(n); clica(p); ok(a and not alta(n),f'{n}: um clique abre, outro sem mexer o mouse recolhe')
    era=http('/cena/estado')['lugares']; a=peca('Fichamento do capítulo'); b=peca('Gasto desta semana'); leva(meio(a),(b[0][0]+b[0][2]//12,b[0][1]+b[0][3]//9)); ok(espera(lambda: http('/cena/estado')['lugares'][0]['id']=='pc_r7' or sorted(http('/cena/estado')['lugares'],key=lambda l:l['o'])[0]['id']=='pc_r7'),'arrastar muda a ordem e o servidor guarda'); ok(not alta('Fichamento do capítulo'),'e não abre'); te('ctrl+z'); ok(espera(lambda: sorted((l for l in http('/cena/estado')['lugares'] if l.get('on')),key=lambda l:l['o'])[0]['id']=='pc_r2'),'Ctrl Z devolve o lugar')
    clica(meio(peca('Gasto desta semana'))); v=espera(lambda: acha('Segunda: 420. Editar')); clica(meio(v)); te('ctrl+a'); escreve('500'); te('Return'); ok(espera(lambda: acha('1.170')),'editar um número refaz o total'); te('ctrl+z'); ok(espera(lambda: acha('1.090')),'e Ctrl Z desfaz'); te('Escape')
    clica(meio(peca('Gasto desta semana')),3); ok(espera(lambda: acha('Refazer')) and acha('Guardar'),'botão direito mostra as ações'); te('Escape')
    clica(meio(peca('Gasto desta semana')),1,'shift'); ok(espera(lambda: acha('Tirar Gasto desta semana')),'Shift e clique aponta'); te('Escape'); ok(not acha('Tirar Gasto desta semana'),'Esc solta')
    caixa=espera(lambda: acha('Fale com a Rami')); leva(meio(peca('3 áudios de Jogo')),meio(caixa)); ok(espera(lambda: acha('Tirar 3 áudios')),'levar até a caixa fala dela'); te('Escape')
    leva(meio(peca('3 áudios de Jogo')),meio(peca('Gasto desta semana')),False); foto('g-juntar'); x('mousemove',*meio(peca('Gasto desta semana'))); x('key','Escape'); time.sleep(.6); x('mouseup',1); time.sleep(1.6); ok(not any(l['id'].startswith('jt_') for l in http('/cena/estado')['lugares']) and not acha('Desfazer: juntas'),'Esc no meio do arrasto cancela')   # sem --clearmodifiers: ele soltaria o botão do mouse antes do Esc
    leva(meio(peca('3 áudios de Jogo')),meio(peca('Gasto desta semana'))); ok(espera(lambda: any(l['id'].startswith('jt_') for l in http('/cena/estado')['lugares'])),'soltar no meio da outra junta'); te('ctrl+z'); ok(espera(lambda: not any(l['id'].startswith('jt_') and l.get('on') for l in http('/cena/estado')['lugares'])),'e Ctrl Z separa')
    f=espera(lambda: acha('Abrir a conversa Economia')); clica(meio(f)); ok(espera(lambda: acha('Fechar a conversa')),'clicar na frente abre a conversa inteira'); te('Escape'); ok(not acha('Fechar a conversa'),'Esc fecha')
    clica(meio(acha('Fale com a Rami'))); escreve('como foi meu dia?'); te('Return'); ok(espera(lambda: acha('como foi meu dia?')),'a pergunta aparece no centro'); time.sleep(2); foto('g-pergunta')
    x('mousemove',L//2,A//2); [x('click',5) for _ in range(30)]; time.sleep(1.5); ok(espera(lambda: any(m.get('vista') for m in http('/cena/estado')['marcas'])),'rolar até o fim marca como lida')
print(f'memória na RAM: {antes} MB ao abrir, {mem()} MB no fim'); print(f'{certos} passaram, {len(falhas)} falharam'); sys.exit(bool(falhas))
