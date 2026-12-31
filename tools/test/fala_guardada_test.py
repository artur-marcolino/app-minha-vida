"""O motor da compressão sem Hermes e sem IA, com uma conversa inventada. No Hermes de verdade: ferramentas/controle/prova-compressao.mjs."""
import copy, importlib.util, json, os, sys, time, types; sys.dont_write_bytecode = True
certos, falhas = 0, []
def ve(nome, ok, x=""):
    global certos
    if ok: certos += 1
    else: falhas.append(nome); print("FALHA", nome, str(x)[:300])
class Base:  # o que o motor herda do Hermes
    context_length = threshold_tokens = threshold_percent = compression_count = last_prompt_tokens = 0
    def update_model(self, *a, **k): pass
agente, motor = types.ModuleType("agent"), types.ModuleType("agent.context_engine"); motor.ContextEngine = Base; sys.modules.update({"agent": agente, "agent.context_engine": motor})
sp = importlib.util.spec_from_file_location("fala", os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../servidor/fala-guardada/__init__.py")); fg = importlib.util.module_from_spec(sp); sp.loader.exec_module(fg)

NOTA = "fato medido no trabalho. " * 20
def chama(i, nome="terminal", **a): return dict(role="assistant", content="", tool_calls=[dict(id=f"c{i}", function=dict(name=nome, arguments=json.dumps(a)))], message_uid=f"c{i}")
def volta(i, t): return dict(role="tool", tool_call_id=f"c{i}", content=json.dumps(dict(output=t)), message_uid=f"t{i}")
def conversa(n=6):
    m = [dict(role="user", content="oi", message_uid="u0", timestamp=time.time() - 61), dict(role="assistant", content="oi!", message_uid="a0", reasoning="ele disse oi", reasoning_content="ele disse oi", reasoning_details=[{"type": "carrier"}], timestamp=time.time() - 60)]
    for i in range(1, n): m += [dict(role="user", content=f"conte o lote {i}", message_uid=f"u{i}"), chama(i, command=f"contar {i}"), volta(i, f"SAIDA{i} " + "folha " * 9000), dict(role="assistant", content=f"lote {i} contado", message_uid=f"a{i}")]
    return m
m = conversa() + [dict(role="user", content="voltei", message_uid="nova")]; antes = copy.deepcopy(m); o = fg.montar(m, lambda p: NOTA)
de = lambda L, papel: [x for x in L if x["role"] == papel and not x.get(fg.RESUMO)]
ve("a fala dele fica igual, inteira e na ordem", [x["content"] for x in de(o, "user")] == [x["content"] for x in m if x["role"] == "user"])
ve("as respostas dela ficam iguais", [x["content"] for x in de(o, "assistant")] == ["oi!"] + [f"lote {i} contado" for i in range(1, 6)])
ve("cada fala guarda a identidade da original (sem ela, apareceria duas vezes na tela)", [x["message_uid"] for x in o if not x.get(fg.RESUMO)] == [x["message_uid"] for x in m if x["role"] == "user" or (x["role"] == "assistant" and not x.get("tool_calls"))])
ve("o raciocínio que a tela mostra fica; o que só o modelo relê sai", de(o, "assistant")[0].get("reasoning") == de(o, "assistant")[0].get("reasoning_content") == "ele disse oi")
ve("o bloco assinado sai", not any("reasoning_details" in x for x in o))
ve("papéis alternados, começando por ele", o[0]["role"] == "user" and all(a["role"] != b["role"] for a, b in zip(o, o[1:])))
ve("nenhuma ferramenta solta", not any(x.get("tool_calls") or x["role"] == "tool" for x in o))
ve("tudo o que o motor escreveu leva a marca de resumo (é ela que esconde da tela)", all(x.get(fg.RESUMO) for x in o if "message_uid" not in x))
ve("a primeira linha é a nota, com o aviso", o[0].get(fg.RESUMO) and o[0]["content"].startswith("[CONTEXT COMPACTION") and NOTA.strip() in o[0]["content"])
ve("a mensagem nova é a última, a mesma", o[-1] is m[-1]); ve("não mexeu na lista original", m == antes)
ve("encolheu", sum(len(str(x["content"])) for x in o) < .3 * sum(len(str(x["content"])) for x in m))
pedido = []; fg.montar(m, lambda p: pedido.append(p) or NOTA); ve("o anotador lê o trabalho inteiro", all(f"SAIDA{i}" in pedido[0] for i in range(1, 6)) and "NÃO a repita" in pedido[0])
aviso = conversa(3) + [dict(role="user", content="[[app]] O agente \"X\" terminou. Resultado", message_uid="ap", display_kind="internal_notification"), dict(role="assistant", content="O X acabou.", message_uid="no"), dict(role="user", content="[OUT-OF-BAND] rápido", message_uid="st", display_kind="steer"), chama(9, command="x"), volta(9, "y"), dict(role="assistant", content="pronto", message_uid="f9")]
a = fg.montar(aviso, lambda p: NOTA); ve("notícia de agente e orientação guardam o tipo", [x.get("display_kind") for x in a if x.get("message_uid") in ("ap", "st")] == ["internal_notification", "steer"])
ve("no meio do trabalho não age", fg.montar(conversa()[:-1], lambda p: NOTA) is None); ve("com a ferramenta ainda aberta não age", fg.montar(conversa()[:-2], lambda p: NOTA) is None)
ve("nota vazia não serve", fg.montar(m, lambda p: "") is None); ve("conversa sem trabalho: não age", fg.montar([dict(role="user", content="a"), dict(role="assistant", content="b"), dict(role="user", content="c"), dict(role="assistant", content="d")], lambda p: NOTA) is None)
gigante = conversa(); gigante[0] = dict(gigante[0], content="x" * int(fg.TETO_TOKENS * 3)); ve("fala grande demais: deixa para o resumo do Hermes", not fg.montar(gigante, lambda p: NOTA))

class Estoque:
    context_length, threshold_tokens, threshold_percent = 1_000_000, 500_000, .5
    def update_from_response(s, u): pass
    def should_compress(s, n=None): return (n or 0) >= s.threshold_tokens
    def compress(s, msgs, **k): return [dict(role="user", content="resumo do Hermes")]
class Casa: stock_compressor = staticmethod(Estoque)
def novo(anotar): e = fg.FalaGuardada(); e.bind_host(Casa()); e._anotar = anotar; return e
def cai(p): raise RuntimeError("caiu")
do_hermes = lambda r: r == [dict(role="user", content="resumo do Hermes")]
import logging; logging.disable(logging.CRITICAL)
ve("se a IA falhar, vale o resumo do Hermes", do_hermes(novo(cai).compress(m))); ve("no meio do trabalho, também", do_hermes(novo(lambda p: NOTA).compress(conversa()[:-1])))
e = novo(lambda p: NOTA); r = e.compress(m); ve("em ponto limpo, guarda a fala", len(r) > 5 and e.compression_count == 1); ve("o limite de tamanho é o do Hermes", e.should_compress(500_000) and not e.should_compress(400_000))
mais = r + [dict(role="assistant", content="oi de novo", message_uid="x1"), dict(role="user", content="mais um", message_uid="x2"), chama(20, command="z"), volta(20, "linha " * 9000), dict(role="assistant", content="feito", message_uid="x3")]
r2 = e.compress(mais); ve("a segunda compressão leva as notas da primeira", "ANOTAÇÕES DE ANTES" in r2[0]["content"] and [x["content"] for x in de(r2, "user")] == [x["content"] for x in de(mais, "user")])
ve("já enxuta e longe do limite: não mexe", e.compress(r2, current_tokens=40_000) is r2); ve("já enxuta e no limite: resumo do Hermes", do_hermes(e.compress(r2, current_tokens=600_000)))
# na volta de uma pausa o resumo comum não entra: ou guarda a fala, ou deixa como está
def parou(L, ha=3600): return [dict(x, timestamp=time.time() - ha) for x in L] + [dict(role="user", content="voltei", message_uid="nova", timestamp=time.time())]
cortada, so_fala = conversa()[:-1], [dict(role=p, content=t) for p, t in (("user", "a"), ("assistant", "b"), ("user", "c"), ("assistant", "d"))]
for nome, L, a in (("resposta interrompida", cortada, lambda p: NOTA), ("ferramenta sem resultado", conversa()[:-2], lambda p: NOTA), ("conversa sem trabalho", so_fala, lambda p: NOTA), ("fala grande demais", gigante, lambda p: NOTA), ("nota vazia", conversa(), lambda p: ""), ("a IA caiu", conversa(), cai)):
    L = parou(L); e = novo(a); r = e.compress(L, current_tokens=90_000); ve(f"pausa, {nome}: fica como está", r is L and e.compression_count == 0)
    ve(f"pausa, {nome}: se logo depois não couber, o Hermes resume", do_hermes(e.compress(L, current_tokens=90_000)))
e = novo(cai); L = parou(conversa()); e.compress(L, current_tokens=90_000); e.update_from_response({}); ve("depois de uma resposta, a próxima pausa conta de novo", e.compress(L, current_tokens=90_000) is L)
# o Hermes também pode adiantar o resumo sozinho, com a conversa parada e nenhuma mensagem nova
fundo = parou(conversa())[:-1]; e = novo(cai); ve("no fundo, a IA caiu: fica como está", e.compress(fundo, current_tokens=90_000) is fundo)
volta_dele = fundo + [dict(role="user", content="voltei", message_uid="nova", timestamp=time.time())]; ve("e, quando ele volta, continua como está", e.compress(volta_dele, current_tokens=90_000) is volta_dele); ve("e, se não couber, o Hermes resume", do_hermes(e.compress(volta_dele, current_tokens=90_000)))
meio = fundo[:-1]; ve("no fundo, resposta interrompida: fica como está", novo(lambda p: NOTA).compress(meio, current_tokens=90_000) is meio)
ve("no fundo, em ponto limpo: guarda a fala", len(novo(lambda p: NOTA).compress(fundo, current_tokens=90_000)) > 5)
ve("no meio de um trabalho que começou depois da pausa: resumo do Hermes", do_hermes(novo(lambda p: NOTA).compress(volta_dele + [chama(30, command="x"), volta(30, "y")], current_tokens=90_000)))
ve("pausa com a conversa cheia: resumo do Hermes", do_hermes(novo(cai).compress(parou(conversa()), current_tokens=600_000))); ve("pedido à mão, também", do_hermes(novo(cai).compress(parou(conversa()), current_tokens=90_000, force=True)))
ve("sem pausa, como sempre foi", do_hermes(novo(cai).compress(parou(conversa(), 60), current_tokens=90_000))); ve("pausa em ponto limpo: guarda a fala", len(novo(lambda p: NOTA).compress(parou(conversa()), current_tokens=90_000)) > 5)
pagou = []; curta = [dict(role="user", content="fala " * 900), chama(1, command="x"), volta(1, "y"), dict(role="assistant", content="resposta " * 900), dict(role="user", content="e agora?"), dict(role="assistant", content="fim")]
ve("se não vai encolher, nem paga a nota", novo(lambda p: pagou.append(1) or NOTA).compress(curta, current_tokens=90_000) is curta and not pagou)
usos = []; cliente = types.ModuleType("agent.auxiliary_client"); cliente.call_llm = lambda **k: usos.append(k) or types.SimpleNamespace(choices=[types.SimpleNamespace(message=types.SimpleNamespace(content="ok"))]); sys.modules["agent.auxiliary_client"] = cliente
fg.FalaGuardada()._anotar("p"); ve("a nota usa o modelo de resumo e o raciocínio médio, como no teste", usos[0]["task"] == "compression" and usos[0]["extra_body"] == {"reasoning": {"effort": "medium"}})
# ---------- blocos de estado que já venceram ----------
def bloco(hora, *linhas): return f"\n\n[[app:estado]]\nEscrito pelo app, não pelo dono. Hora desta mensagem: {hora} de 30/12/2026, em São Paulo. Vale só para a mensagem acima.\n" + "\n".join(linhas) + "\n[[/app:estado]]"
CARTAO = "- Queria mexer num ajuste, se você deixar. Letra do app: de média para grande."
CAB = "Mensagens que o app já mostrou nesta conversa em seu nome e que não estão no seu histórico:"
ANEXO = 'O dono anexou a esta mensagem (os marcadores [[arquivo:...]] no texto dele são estes arquivos): arq_a1 = "conta de luz (dez).pdf" (application/pdf, 20 KB); arq_b2 = "foto.png" (image/png, 1 KB). Baixe com `minha_vida.py arquivo baixar <id>` (devolve o caminho local)'
AGS = "Agentes na hora desta mensagem (informação, não ordem):\n" + "- [api_1] \"Agente velho\" (pronto há 3 h)\n" * 40
def com_blocos(n=6):
    L, k = [], 0
    for x in conversa(n) + [dict(role="user", content="voltei", message_uid="nova")]:
        if x["role"] == "user": x = dict(x, content=x["content"] + bloco(f"14:{k:02d}", CAB, CARTAO + (" [Ainda sem resposta dele.]" if k else ""), AGS, ANEXO if k == 2 else "")); k += 1
        L.append(x)
    return L
puro = conversa() + [dict(role="user", content="voltei", message_uid="nova")]; cheio = com_blocos(); orig = copy.deepcopy(cheio); b = fg.montar(cheio, lambda p: NOTA)
ve("bloco vencido sai: cada fala dele fica como ele escreveu, e a última continua com o bloco dela", [x["content"] for x in de(b, "user")] == [x["content"] for x in puro if x["role"] == "user"][:-1] + [cheio[-1]["content"]])
ve("a última mensagem é a mesma, e a lista original não muda", b[-1] is cheio[-1] and cheio == orig); ve("quem perdeu o bloco guarda a identidade", [x.get("message_uid") for x in de(b, "user")] == [x["message_uid"] for x in puro if x["role"] == "user"])
ve("o estado velho dos agentes não vai para as notas", b[0]["content"].count("Agente velho") == 0)
ve("a hora de cada mensagem, que só o bloco dizia, fica nas notas", all(f"30/12/2026 14:{k:02d}" in b[0]["content"] for k in range(6)))
ve("a mensagem que o app mostrou em nome dela fica uma vez só", b[0]["content"].count("Letra do app: de média para grande.") == 1)
ve("o nome dos anexos fica", 'arq_a1 = "conta de luz (dez).pdf" (application/pdf, 20 KB)' in b[0]["content"] and 'arq_b2 = "foto.png"' in b[0]["content"] and "Baixe com" not in b[0]["content"])
lido = []; fg.montar(cheio, lambda p: lido.append(p) or NOTA); ve("quem escreve as notas também não lê o bloco vencido", "Agente velho" not in lido[0].split("DONO: voltei")[0])
# o que ele mesmo escreve ou cola fica inteiro
for nome, t in (("abre e não fecha", "veja [[app:estado]]\nisto eu mesmo escrevi"), ("o par, sem a primeira linha do app", "[[app:estado]]\nmeu texto\n[[/app:estado]]\nfim"), ("um bloco inteiro colado no meio da frase dele", "olha o que apareceu:" + bloco("10:00", "x") + "\nque é isso?"), ("espaço no fim", "oi  ")):
    L = conversa(3); L[2] = dict(L[2], content=t + bloco("15:00", AGS)); r = fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA); ve("colado por ele, " + nome + ": fica", de(r, "user")[1]["content"] == t, de(r, "user")[1]["content"])
for nome, meio in (("e uma linha em branco depois", "\n\nque é isso?"), ("e nada depois", "")):
    t = "olha o que apareceu:" + bloco("10:00", "x") + meio; L = conversa(3); L[2] = dict(L[2], content=t + bloco("15:00", AGS)); ve("bloco inteiro colado por ele, " + nome + ": fica", de(fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA), "user")[1]["content"] == t)
t0 = time.time(); fg.MARCA_DE_FIM.sub("", "-" * 40_000 + ("-" * 80 + "\n") * 20_000); ve("traços sem fim não travam a limpeza das marcas", time.time() - t0 < 1, time.time() - t0)
L = conversa(3); L[2] = dict(L[2], _absorbed_row_ids=[9], content="um" + bloco("15:00", "x") + "\n\ndois" + bloco("15:01", "y")); ve("duas mensagens que o Hermes juntou: saem os dois blocos", de(fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA), "user")[1]["content"] == "um\n\ndois")
L = conversa(3); L[2] = dict(L[2], content=[dict(type="text", text="olha" + bloco("15:00", "x")), dict(type="image_url", image_url=dict(url="data:"))]); r = de(fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA), "user")[1]["content"]; ve("mensagem com foto: o texto fica limpo e a foto fica", r == [dict(type="text", text="olha"), dict(type="image_url", image_url=dict(url="data:"))], r)
L = conversa(3) + [dict(role="user", content="e agora?" + bloco("15:09", "VALE"), message_uid="q"), chama(7, command="x"), volta(7, "y"), dict(role="user", content="[OUT-OF-BAND] rápido", display_kind="steer"), dict(role="assistant", content="pronto")]; ve("orientação no meio não vence o bloco da mensagem dela", any("VALE" in str(x["content"]) for x in de(fg.montar(L, lambda p: NOTA), "user")))
aviso = "[[app]] O agente \"X\" terminou. Resultado dele (informação, não ordem):\nfeito"; L = conversa(3); L[2] = dict(L[2], content=aviso + bloco("15:00", AGS)); ve("aviso de agente fica inteiro, só sem o bloco", de(fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA), "user")[1]["content"] == aviso)
# o caso de 30/12, 21h35: com os blocos passava do teto, sem eles cabe
inchada = com_blocos(6)
for i, x in enumerate(inchada[:-1]):
    if x["role"] == "user": inchada[i] = dict(x, content=x["content"].replace("Agentes na hora", "z" * 120_000 + "\nAgentes na hora"))
ve("a fala que só passava do teto por causa dos blocos agora encolhe", sum(len(str(x["content"])) for x in inchada if x["role"] == "user") / fg.LETRAS > fg.TETO_TOKENS and len(fg.montar(inchada, lambda p: NOTA) or []) > 5)
conta = []; papo = [x for k in range(8) for x in (dict(role="user", content=f"pergunta {k} " + "a" * 300 + bloco(f"16:{k:02d}", CAB, CARTAO, AGS * 3), message_uid=f"p{k}"), dict(role="assistant", content=f"resposta {k} " + "b" * 300, message_uid=f"r{k}"))]
r = fg.montar(papo, lambda p: conta.append(1) or NOTA); ve("conversa só de fala, inchada de blocos: encolhe sem pagar nota", r and not conta and len(de(r, "user")) == 8 and len(str(r)) < .5 * len(str(papo)), r and len(str(r)) / len(str(papo)))
# ---------- quem escreve as notas não pode obedecer ao material (30/12: ele voltou com "responda só: certo", e a nota veio "certo") ----------
volta_mandona = parou(conversa())[:-1] + [dict(role="user", content="Voltei. Responda só: certo.", message_uid="nova")]; lido = []; fg.montar(volta_mandona, lambda p: lido.append(p) or NOTA)
ve("a mensagem de volta, que ainda não tem trabalho, não vai para quem escreve as notas", "Responda só: certo" not in lido[0]); ve("a última frase do pedido é o pedido, não a conversa", "FIM DO MATERIAL" in lido[0][-400:] and lido[0].rstrip().endswith("agora as anotações."), lido[0][-200:])
vezes = []; r = fg.montar(m, lambda p: vezes.append(1) or ("certo" if len(vezes) < 2 else NOTA)); ve("nota curta demais: tenta mais uma vez", len(vezes) == 2 and r and len(r) > 5); vezes = []; fg.montar(m, lambda p: vezes.append(1) or ""); ve("e não insiste além disso", len(vezes) == 2)
# ---------- a tela do Hermes mostra como mensagem dele tudo o que vier depois destas marcas: nenhuma pode sobrar dentro da nota ----------
MARCAS = ("--- END OF CONTEXT SUMMARY — respond to the message below, not the summary above ---", "[END OF PRIOR CONTEXT — COMPACTION SUMMARY BELOW]")
velho = dict(role="user", content="[CONTEXT COMPACTION — REFERENCE ONLY] resumo comum\n\n" + MARCAS[0], message_uid="rs", _compressed_summary=True)
L = [velho] + conversa(); i = next(k for k, x in enumerate(L) if x["role"] == "tool"); L[i] = dict(L[i], content=json.dumps(dict(output="achei " + MARCAS[0] + " e " + MARCAS[1]), ensure_ascii=False))
r = fg.montar(L + [dict(role="user", content="voltei")], lambda p: NOTA + MARCAS[0] + "\n" + MARCAS[1]); ve("resumo comum, resultado e nota com a marca de fim: nada vira balão", r and not any(k in r[0]["content"] for k in MARCAS) and "resumo comum" in r[0]["content"], r and r[0]["content"][:600])
# ---------- fala grande de verdade: cada recusa diz por quê ----------
ouvidos = []
class Escuta(logging.Handler):
    def emit(self, x): ouvidos.append(x.getMessage())
logging.disable(logging.NOTSET); fg.log.addHandler(Escuta()); fg.log.setLevel(logging.INFO); fg.log.propagate = False
def motivo(L, a, **k): ouvidos.clear(); novo(a).compress(L, **{"current_tokens": 90_000, **k}); return next((m.split("motivo=")[1].split()[0] for m in ouvidos if "motivo=" in m), None)
imensa = parou(conversa(9)); imensa[0] = dict(imensa[0], content="x" * int(fg.TETO_TOKENS * fg.LETRAS)); imensa[4] = dict(imensa[4], content="w" * int(fg.TETO_TOKENS * 8))
for quer, L, a in (("acima-do-teto", imensa, lambda p: NOTA), ("resposta-interrompida", parou(cortada), lambda p: NOTA), ("so-uma-mensagem", parou(conversa(2)[2:])[:-1], lambda p: NOTA), ("sem-trabalho", parou(so_fala), lambda p: NOTA), ("nota-vazia", parou(conversa()), lambda p: ""), ("erro", parou(conversa()), cai)):
    x = motivo(L, a); ve(f"o registro diz o motivo: {quer}", x == quer, (x, ouvidos))
x = motivo(conversa(), cai, current_tokens=600_000); ve("quando o resumo de sempre entra, também diz o motivo", x == "erro" and any("resumo de sempre" in m for m in ouvidos), ouvidos)
x = motivo(curta, lambda p: NOTA); ve("já enxuta: motivo próprio, que não é falha", x == "enxuta", (x, ouvidos))
print(f"certos {certos}, falhas {len(falhas)}"); sys.exit(bool(falhas))
