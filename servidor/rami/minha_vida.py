# Ferramenta de linha de comando do Hermes para os dados do app Minha Vida.
# Fala com o servidor do app (/api/agente/*) usando o token MINHA_VIDA_AGENT_TOKEN do .env do Hermes.
# Saída sempre em JSON. Uso (rode com o python do Hermes ou python3):
#   minha_vida.py resumo [--dia AAAA-MM-DD]
#   minha_vida.py listar <modulo> [--q texto] [--de AAAA-MM-DD] [--ate AAAA-MM-DD] [--limite N] [--id ID]
#   minha_vida.py criar <modulo> '<json>'
#   minha_vida.py editar <modulo> <id> '<json>'
#   minha_vida.py apagar <modulo> <id>
#   minha_vida.py marcar-habito <id> [--dia AAAA-MM-DD] [--valor N] [--desmarcar]
#   minha_vida.py conta-paga <id> [--mes AAAA-MM] [--nao]
#   minha_vida.py agenda [--de AAAA-MM-DD] [--ate AAAA-MM-DD]
#   minha_vida.py agenda-criar '<json>'      (titulo, inicio, fim?, dia_inteiro?, descricao?, local?, agenda?, aviso? em minutos, repete? ex. {"f":"semana","dias":[1,3],"ate":"2027-06-30"})
#   minha_vida.py vr                                                        (resta, dá por dia, dia em que acaba, registros)
#   minha_vida.py vr registrar <valor> [--desc Almoço] [--dia AAAA-MM-DD]
#   minha_vida.py vr saldo <valor>                                          (o que o aplicativo do VR mostra; a diferença entra como "Não registrado")
#   minha_vida.py vr editar <id> [--valor N] [--desc T] [--dia D] | vr apagar <id>
#   minha_vida.py vr ajustes [--dia-da-recarga 1..31|ultimo-util] [--valor N] [--acumula sim|nao]
#   minha_vida.py vr recarga <AAAA-MM-DD>                                   (uma recarga só caiu nesse dia; a regra não muda)
#   minha_vida.py nota propor <id> '{"texto":"a nota inteira, como ficaria","titulo"?:"...","resumo":"Mais 2 em Levar"}'   (ele vê na nota e decide; nada muda antes)
#   minha_vida.py nota imagem <img_id> [--pasta DIR]                        (a imagem de ![Foto](imagem:<img_id>) -> caminho local)
#   minha_vida.py historico
#   minha_vida.py desfazer <n>
#   minha_vida.py arquivo enviar <caminho> --conversa ID [--nome NOME]   (manda ao dono; ponha o "marcador" devolvido na resposta)
#   minha_vida.py arquivo baixar <arq_id> [--pasta DIR]                    (anexo do dono -> caminho local)
#   minha_vida.py arquivo listar --conversa ID
#   minha_vida.py arquivo transcrever <arq_id>                             (mensagem de voz -> texto; também mostra no app)
#   minha_vida.py anotar <tema> '<fato>'                                   (fato novo sobre o dono, na skill perfil-<tema>)
#   minha_vida.py agente criar --conversa ID --titulo T --objetivo O [--pronto P] [--projeto DIR] [--nao-mexer X] [--modelo opus|sonnet] [--raciocinio muito-alto --porque MOTIVO] [--pesado]   (modelo: sem dizer, vale o ajuste "Modelo dos agentes". pesado: quase todo o tempo com emulador, compilação, vídeo ou navegador sem tela; só um por vez)
#   minha_vida.py agente listar [--conversa ID] | ver <id> | corrigir <id> --texto T [--modelo opus|sonnet] [--raciocinio muito-alto --porque MOTIVO] | parar <id>   (corrigir: ele segue com o modelo dele; --modelo troca dali em diante)
#      (raciocínio: Alto sempre. muito-alto só pede: quem libera é o dono, no cartão do Controle, e o agente espera a resposta)
#   minha_vida.py ideia guardar --titulo T --objetivo O [--porque P] [--conversa ID] | ideia listar   (fica na coluna Ideias do Quadro; nada trabalha até ele começar)
#   minha_vida.py destaque listar [--conversa ID]                           (os que continuam na Mesa dele sem resposta; sem --conversa, a conversa em que você está)
#   minha_vida.py destaque fechar <dq_... ou arq_...> [outro ...] [--conversa ID]   (ele já respondeu falando: some de todos os aparelhos, sem mensagem)
#   minha_vida.py oficina [ver <id>]                                        (a oficina noturna: ligada?, ideias, placar; uma ideia inteira, com os crivos)
#   minha_vida.py oficina ligar | desligar
#   minha_vida.py oficina direcao [economia | problemas --porque T]          (o que o motor procura primeiro; sem nada, mostra a que vale e o histórico. Só a Rami muda, respondendo ao dono)
#   minha_vida.py oficina no-ar <id> | medir <id> --resultado N --como T | desfeita <id> --porque T
#   (nem o crivo da Rami nem o sim dele têm comando: vale o que é dito na conversa Oficina noturna. no-ar só registra, depois de publicado)
# Módulos: tasks, notes, events, habits, bills, tx, lembretes
import functools, json, os, re, sys, urllib.error, urllib.parse, urllib.request

CASA = os.environ.get("HERMES_HOME") or os.path.expanduser("~/.hermes")
ENV = os.path.join(CASA, ".env")
PUBLICO, DIRETO = "https://minha-vida.minha-vida-app.workers.dev", "http://127.0.0.1:8795"


def cfg():
    vals = {}
    with open(ENV, encoding="utf-8") as f:
        for linha in f:
            m = re.match(r"^([A-Z0-9_]+)=(.*)$", linha.strip())
            if m:
                vals[m.group(1)] = m.group(2).strip()
    url = os.environ.get("MINHA_VIDA_URL") or vals.get("MINHA_VIDA_URL") or PUBLICO
    return perto(url.rstrip("/")), vals["MINHA_VIDA_AGENT_TOKEN"]


@functools.lru_cache(maxsize=None)
def perto(url):
    """O servidor mora nesta máquina: falar direto com ele não gasta os pedidos do dia na Cloudflare e segue funcionando quando eles acabam. MINHA_VIDA_PUBLICO=1 obriga o endereço público."""
    if url != PUBLICO or os.environ.get("MINHA_VIDA_PUBLICO") == "1":
        return url
    try:
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(DIRETO + "/saude", timeout=2) as r:
            o = json.loads(r.read(200))
        return DIRETO if o.get("ok") is True and re.fullmatch(r"[0-9a-f]{7,40}", str(o.get("versao"))) else url
    except Exception:  # noqa: BLE001 - em outra máquina, ou com o servidor parado: pelo endereço público
        return url


def chamar(metodo, caminho, corpo=None, query=None):
    base, token = cfg()
    q = {k: v for k, v in (query or {}).items() if v not in (None, "", False)}
    url = base + "/api/agente" + caminho + ("?" + urllib.parse.urlencode(q) if q else "")
    req = urllib.request.Request(url, method=metodo, data=json.dumps(corpo).encode("utf-8") if corpo is not None else None,
                                 headers={"authorization": "Bearer " + token, "content-type": "application/json", "user-agent": "hermes-minha-vida/1"})
    try:
        with urllib.request.urlopen(req, timeout=45) as r:
            return json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        try:
            err = json.loads(e.read())
        except Exception:  # noqa: BLE001
            err = {}
        return {"erro": (err.get("error") or {}).get("message") or f"HTTP {e.code}", "status": e.code}
    except Exception as e:  # noqa: BLE001
        return {"erro": f"Sem conexão com o app: {e}"}


PASTA_ANEXOS = os.path.join(CASA, "hub", "anexos")


def bruto(metodo, caminho, dados=None, query=None, tipo="application/octet-stream"):
    base, token = cfg()
    q = {k: v for k, v in (query or {}).items() if v not in (None, "", False)}
    url = base + "/api/agente" + caminho + ("?" + urllib.parse.urlencode(q) if q else "")
    req = urllib.request.Request(url, method=metodo, data=dados,
                                 headers={"authorization": "Bearer " + token, "content-type": tipo, "user-agent": "hermes-minha-vida/1"})
    try:
        r = urllib.request.urlopen(req, timeout=120)
        return r, None
    except urllib.error.HTTPError as e:
        try:
            err = json.loads(e.read())
        except Exception:  # noqa: BLE001
            err = {}
        return None, {"erro": (err.get("error") or {}).get("message") or f"HTTP {e.code}", "status": e.code}
    except Exception as e:  # noqa: BLE001
        return None, {"erro": f"Sem conexão com o app: {e}"}


SCRIPT_WHISPER = r'''
import json, sys, warnings
warnings.filterwarnings("ignore")
from faster_whisper import WhisperModel
# large-v3-turbo: bem mais preciso que o small em português (fala rápida, barulho); ~20 s por mensagem na CPU
m = WhisperModel("large-v3-turbo", device="cpu", compute_type="int8", cpu_threads=8)
segs, info = m.transcribe(sys.argv[1], language="pt", vad_filter=True, beam_size=5,
                          condition_on_previous_text=False, hotwords="Hermes Claude Gemini Antigravity Minha Vida")
print(json.dumps({"texto": " ".join(s.text.strip() for s in segs).strip(), "duracao": info.duration}, ensure_ascii=False))
'''


def python_com_whisper():
    import glob, subprocess
    cands = [sys.executable] + sorted(glob.glob(os.path.join(CASA, "installs", "*", "environments", "*", "venv", "bin", "python")), key=os.path.getmtime, reverse=True)
    for py in cands:
        try:
            if subprocess.run([py, "-c", "import faster_whisper"], capture_output=True, timeout=60).returncode == 0:
                return py
        except Exception:  # noqa: BLE001
            pass
    return None


def transcrever(caminho):
    """Transcreve com faster-whisper (large-v3-turbo, português) no próprio computador."""
    import subprocess
    py = python_com_whisper()
    if not py:
        return None, "faster-whisper não está instalado (rode: hermes pm install --extra stt-whisper)."
    r = subprocess.run([py, "-c", SCRIPT_WHISPER, caminho], capture_output=True, timeout=600, encoding="utf-8", errors="replace")
    linhas = [l for l in (r.stdout or "").splitlines() if l.strip().startswith("{")]
    if r.returncode != 0 or not linhas:
        return None, "Falha ao transcrever: " + (r.stderr or "")[-300:]
    return json.loads(linhas[-1]).get("texto", ""), None


def arquivo(a):
    sub = a.pop(0) if a else ""
    conv = opt(a, "--conversa")
    if sub == "enviar":
        nome = opt(a, "--nome")
        if not a or not conv:
            return {"erro": "Uso: arquivo enviar <caminho> --conversa ID [--nome NOME]"}
        caminho = os.path.expanduser(a[0])
        if not os.path.isfile(caminho):
            return {"erro": f"Arquivo não encontrado: {caminho}"}
        if os.path.getsize(caminho) > 20 * 1024 * 1024:
            return {"erro": "Arquivo grande demais (máximo 20 MB)."}
        import mimetypes
        tipo = mimetypes.guess_type(caminho)[0] or "application/octet-stream"
        with open(caminho, "rb") as f:
            dados = f.read()
        r, err = bruto("POST", "/arquivos", dados, {"conversa": conv, "nome": nome or os.path.basename(caminho)}, tipo)
        if err:
            return err
        out = json.loads(r.read() or b"{}")
        out["dica"] = "Ponha o marcador na sua resposta, no ponto onde o arquivo deve aparecer."
        return out
    if sub == "baixar":
        pasta = opt(a, "--pasta") or PASTA_ANEXOS
        if not a or not re.match(r"^arq_[a-z0-9]{20}$", a[0]):
            return {"erro": "Uso: arquivo baixar <arq_id> [--pasta DIR]"}
        r, err = bruto("GET", "/arquivos/" + a[0])
        if err:
            return err
        nome = urllib.parse.unquote(r.headers.get("x-nome") or a[0])
        nome = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", nome).strip(" .") or a[0]
        os.makedirs(pasta, exist_ok=True)
        destino = os.path.join(pasta, a[0] + "_" + nome)
        with open(destino, "wb") as f:
            f.write(r.read())
        return {"ok": True, "caminho": destino, "nome": nome, "tipo": r.headers.get("x-tipo"), "tamanho": os.path.getsize(destino)}
    if sub == "transcrever":
        if not a or not re.match(r"^arq_[a-z0-9]{20}$", a[0]):
            return {"erro": "Uso: arquivo transcrever <arq_id>"}
        baixado = arquivo(["baixar", a[0]])
        if baixado.get("erro"):
            return baixado
        texto, err = transcrever(baixado["caminho"])
        if err:
            return {"erro": err, "caminho": baixado["caminho"]}
        if texto:
            chamar("POST", f"/arquivos/{a[0]}/transcricao", {"texto": texto})
        return {"ok": True, "transcricao": texto or "(áudio sem fala reconhecível)", "caminho": baixado["caminho"]}
    if sub == "listar":
        if not conv:
            return {"erro": "Uso: arquivo listar --conversa ID"}
        return chamar("GET", "/arquivos", query={"conversa": conv})
    return {"erro": "Uso: arquivo enviar|baixar|listar ..."}


def agente(a):
    acao = a.pop(0) if a else ""
    if acao == "criar":
        corpo = {"conversa": opt(a, "--conversa"), "titulo": opt(a, "--titulo"), "objetivo": opt(a, "--objetivo"), "pronto_quando": opt(a, "--pronto"),
                 "projeto": opt(a, "--projeto"), "nao_mexer": opt(a, "--nao-mexer"), "modelo": opt(a, "--modelo"), "raciocinio": opt(a, "--raciocinio"), "porque": opt(a, "--porque"), "peso": "pesado" if opt(a, "--pesado", flag=True) else None}
        faltam = [k for k in ("conversa", "titulo", "objetivo") if not corpo[k]]
        if faltam:
            return {"erro": "Falta --" + ", --".join(faltam)}
        return chamar("POST", "/trabalhos", {k: v for k, v in corpo.items() if v})
    if acao == "listar":
        r = chamar("GET", "/trabalhos", query={"conversa": opt(a, "--conversa")})
        # a lista é para se achar; o resultado inteiro vem em "ver"
        return r if r.get("erro") else {"agentes": [{**x, "resultado": (x.get("resultado") or "")[:300]} for x in r.get("agentes", [])][:15]}
    if acao in ("ver", "corrigir", "parar") and a:
        caminho = "/trabalhos/" + urllib.parse.quote(a.pop(0), safe="")
        if acao == "ver":
            return chamar("GET", caminho)
        return chamar("POST", f"{caminho}/{acao}", {k: v for k, v in (("texto", opt(a, "--texto") or ""), ("modelo", opt(a, "--modelo")), ("raciocinio", opt(a, "--raciocinio")), ("porque", opt(a, "--porque"))) if v is not None} if acao == "corrigir" else {})
    return {"erro": "Uso: agente criar|listar|ver|corrigir|parar ... Rode com --help."}


def ideia(a):
    acao = a.pop(0) if a else ""
    if acao == "listar":
        return chamar("GET", "/ideias")
    if acao == "guardar":
        corpo = {"titulo": opt(a, "--titulo"), "objetivo": opt(a, "--objetivo"), "porque": opt(a, "--porque"), "conversa": opt(a, "--conversa"), "pronto_quando": opt(a, "--pronto"), "peso": "pesado" if opt(a, "--pesado", flag=True) else None}
        faltam = [k for k in ("titulo", "objetivo") if not corpo[k]]
        if faltam:
            return {"erro": "Falta --" + ", --".join(faltam)}
        return chamar("POST", "/ideias", {k: v for k, v in corpo.items() if v})
    return {"erro": "Uso: ideia guardar|listar ... Rode com --help."}


def destaque(a):
    acao = a.pop(0) if a else ""
    conv = opt(a, "--conversa") or os.environ.get("HERMES_SESSION_ID") or ""
    if not conv:
        return {"erro": "Falta --conversa ID"}
    if acao == "listar" and not a:
        return chamar("GET", "/destaques", query={"conversa": conv})
    if acao == "fechar" and a and all(re.match(r"^(?:dq|arq|pc|api)_[A-Za-z0-9_]+$", x) for x in a):
        r = chamar("POST", "/destaques/fechar", {"conversa": conv, "ids": a})
        return {**r, "erro": "Nenhum deles está aberto nesta conversa: veja com destaque listar."} if r.get("ok") and not r.get("fechados") else r
    return {"erro": "Uso: destaque listar | destaque fechar <dq_... ou arq_...> [outro ...] [--conversa ID]"}


def oficina(a):
    uso = {"erro": "Uso: oficina [ver <id>] | ligar | desligar | direcao [economia|problemas --porque T] | no-ar | medir | desfeita. Rode com --help."}
    acao = a.pop(0) if a else "ver"
    if acao == "ver":
        return chamar("GET", "/oficina" + ("/" + urllib.parse.quote(a[0], safe="") if a else ""))
    # daqui para baixo muda alguma coisa: palavra que o comando não conhece não é ignorada, e nada é pedido ao servidor
    if acao in ("ligar", "desligar"):
        return uso if a else chamar("POST", "/oficina/chave", {"ligada": acao == "ligar"})
    if acao == "direcao":
        if not a:
            r = chamar("GET", "/oficina")
            return {k: r.get(k) for k in ("direcao", "direcoes")} if "direcoes" in r else r
        corpo = {"direcao": a.pop(0), "porque": opt(a, "--porque") or "", "conversa": os.environ.get("HERMES_SESSION_ID") or ""}
        return uso if a else chamar("POST", "/oficina/direcao", corpo)
    if acao == "historia" and a:
        return uso if len(a) > 1 else chamar("POST", "/oficina/historia", {"arquivo": a[0]})
    if acao == "primeira":
        corpo = {"mudanca": opt(a, "--mudanca") or ""}
        return uso if a else chamar("POST", "/oficina/primeira", corpo)
    campos = {"no-ar": [], "medir": ["resultado", "como"], "desfeita": ["porque"]}
    if acao not in campos or not a:
        return uso
    corpo = {"id": a.pop(0), **{c: opt(a, "--" + c) for c in campos[acao]}}
    if a:
        return uso
    if acao == "medir":
        corpo["resultado"] = float(corpo["resultado"] or "nan")
    return chamar("POST", "/oficina/" + acao, {k: v for k, v in corpo.items() if v is not None})


USO_VR = "Uso: vr | vr registrar <valor> [--desc T] [--dia D] | vr saldo <valor> | vr editar <id> [--valor N] [--desc T] [--dia D] | vr apagar <id> | vr ajustes [--dia-da-recarga N|ultimo-util] [--valor N] [--acumula sim|nao] | vr recarga <AAAA-MM-DD>"


def vr(a):
    acao = a.pop(0) if a else ""
    campos = {"valor": opt(a, "--valor"), "descricao": opt(a, "--desc"), "dia": opt(a, "--dia"), "dia_da_recarga": opt(a, "--dia-da-recarga"), "acumula": opt(a, "--acumula")}
    campos = {k: v for k, v in campos.items() if v is not None}
    if not acao:
        return chamar("GET", "/vr")
    if acao == "registrar" and (a or "valor" in campos):
        return chamar("POST", "/vr", {"valor": a[0], **campos} if a else campos)
    if acao == "saldo" and a:
        return chamar("POST", "/vr/saldo", {"saldo": a[0]})
    if acao == "recarga" and a:
        return chamar("POST", "/vr/recarga", {"dia": a[0]})
    if acao == "ajustes" and campos:
        return chamar("PATCH", "/vr/ajustes", campos)
    if acao in ("editar", "apagar") and a:
        return chamar("PATCH" if acao == "editar" else "DELETE", "/vr/" + urllib.parse.quote(a[0], safe=""), campos if acao == "editar" else None)
    return {"erro": USO_VR}


def nota(a):
    if len(a) == 3 and a[0] == "propor":
        return chamar("POST", "/propostas", {**js(a[2]), "nota": a[1]})
    pasta = opt(a, "--pasta") or PASTA_ANEXOS
    if len(a) != 2 or a[0] != "imagem" or not re.match(r"^img_[a-z0-9]{20}$", a[1]):
        return {"erro": "Uso: nota propor <id> '<json>' | nota imagem <img_id> [--pasta DIR]"}
    r, err = bruto("GET", "/imagens/" + a[1])
    if err:
        return err
    tipo = r.headers.get("content-type", "")
    os.makedirs(pasta, exist_ok=True)
    destino = os.path.join(pasta, a[1] + "." + tipo.rsplit("/", 1)[-1].replace("jpeg", "jpg"))
    with open(destino, "wb") as f:
        f.write(r.read())
    return {"ok": True, "caminho": destino, "tipo": tipo, "tamanho": os.path.getsize(destino)}


def opt(args, nome, flag=False):
    if nome not in args:
        return False if flag else None
    i = args.index(nome)
    args.pop(i)
    return True if flag else args.pop(i)


def js(texto):
    try:
        o = json.loads(texto)
        if isinstance(o, dict):
            return o
    except Exception:  # noqa: BLE001
        pass
    print(json.dumps({"erro": "O último argumento precisa ser um objeto JSON entre aspas simples."}, ensure_ascii=False))
    sys.exit(2)


def main():
    a = sys.argv[1:]
    if not a or a[0] == "ajuda" or "-h" in a or "--help" in a:  # em qualquer posição: pedir ajuda nunca executa o comando
        ajuda = open(__file__, encoding="utf-8").read().split("import")[0]
        print("\n".join(l for l in ajuda.split("\n") if "oficina" in l.lower()) if a[:1] == ["oficina"] else ajuda)
        return
    cmd = a.pop(0)
    if cmd == "resumo":
        out = chamar("GET", "/resumo", query={"dia": opt(a, "--dia")})
    elif cmd == "listar":
        mod = a.pop(0)
        out = chamar("GET", f"/dados/{mod}", query={"q": opt(a, "--q"), "de": opt(a, "--de"), "ate": opt(a, "--ate"), "limite": opt(a, "--limite"), "id": opt(a, "--id")})
    elif cmd == "criar":
        out = chamar("POST", f"/dados/{a[0]}", js(a[1]))
    elif cmd == "editar":
        out = chamar("PATCH", f"/dados/{a[0]}/{urllib.parse.quote(a[1])}", js(a[2]))
    elif cmd == "apagar":
        out = chamar("DELETE", f"/dados/{a[0]}/{urllib.parse.quote(a[1])}")
    elif cmd == "marcar-habito":
        hid = a.pop(0)
        corpo = {"dia": opt(a, "--dia"), "valor": opt(a, "--valor"), "desmarcar": opt(a, "--desmarcar", True)}
        out = chamar("POST", f"/dados/habits/{urllib.parse.quote(hid)}/marcar", {k: v for k, v in corpo.items() if v})
    elif cmd == "conta-paga":
        cid = a.pop(0)
        out = chamar("POST", f"/dados/bills/{urllib.parse.quote(cid)}/pago", {"mes": opt(a, "--mes"), "pago": not opt(a, "--nao", True)})
    elif cmd == "agenda":
        out = chamar("GET", "/agenda", query={"de": opt(a, "--de"), "ate": opt(a, "--ate")})
    elif cmd == "agenda-criar":
        out = chamar("POST", "/agenda", js(a[0]))
    elif cmd == "vr":
        out = vr(a)
    elif cmd == "nota":
        out = nota(a)
    elif cmd == "historico":
        out = chamar("GET", "/historico")
    elif cmd == "desfazer":
        out = chamar("POST", f"/desfazer/{int(a[0])}")
    elif cmd == "arquivo":
        out = arquivo(a)
    elif cmd == "agente":
        out = agente(a)
    elif cmd == "ideia":
        out = ideia(a)
    elif cmd == "destaque":
        out = destaque(a)
    elif cmd == "oficina":
        out = oficina(a)
    elif cmd == "anotar":
        from anotar_dono import anotar
        out = anotar(a[0], a[1]) if len(a) == 2 else {"erro": "Uso: anotar <tema> '<fato>'"}
    else:
        out = {"erro": f"Comando desconhecido: {cmd}. Rode com --help."}
    print(json.dumps(out, ensure_ascii=False, indent=1))
    if isinstance(out, dict) and out.get("erro"):
        sys.exit(1)


if __name__ == "__main__":
    main()
