"""A visão leve da conversa por voz (servidor/fala-guardada/leve.py), sem Hermes e sem IA, com conversa inventada. No Hermes de verdade: docs/nativo/VOZ-LEVE.md, "Provar"."""
import copy, importlib.util, json, logging, os, sys, types; sys.dont_write_bytecode = True; logging.disable(logging.CRITICAL)
certos, falhas = 0, []
def ve(nome, ok, x=""):
    global certos
    if ok: certos += 1
    else: falhas.append(nome); print("FALHA", nome, str(x)[:400])
class Base: context_length = threshold_tokens = threshold_percent = compression_count = last_prompt_tokens = 0
agente, motor = types.ModuleType("agent"), types.ModuleType("agent.context_engine"); motor.ContextEngine = Base; sys.modules.update({"agent": agente, "agent.context_engine": motor})
P = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../servidor/fala-guardada"); sp = importlib.util.spec_from_file_location("fala", P + "/__init__.py", submodule_search_locations=[P]); fg = importlib.util.module_from_spec(sp); sys.modules["fala"] = fg; sp.loader.exec_module(fg)
from fala import leve as L

bloco = lambda h, x="": f"\n\n[[app:estado]]\nEscrito pelo app, não pelo dono. Hora desta mensagem: {h} de 31/12/2026, em São Paulo. Vale só para a mensagem acima.{x}\n[[/app:estado]]"
VOZ = "\n" + L.MARCA + " Esta mensagem ele falou em voz alta."
def dele(t, voz=False, h="10:00", x=""): return dict(role="user", content=t + bloco(h, x + (VOZ if voz else "")))
def dela(t): return dict(role="assistant", content=t, reasoning_details=[dict(type="assinado")])
def usa(i, arg="x", saida="y"): return [dict(role="assistant", content="", tool_calls=[dict(id=f"c{i}", function=dict(name="terminal", arguments=json.dumps(dict(command=arg))))]), dict(role="tool", tool_call_id=f"c{i}", content=json.dumps(dict(output=saida)))]
SIS = dict(role="system", content="instruções")
NOTA = "[CONTEXT COMPACTION: x]\n\n[ANOTAÇÕES DO TRABALHO ATÉ AQUI]\n# Um\n- fato antigo 77\n" + "- linha de nota\n" * 30 + "\n[FIM DAS ANOTAÇÕES]\n\n[O TRABALHO DE CADA RESPOSTA, EM UMA LINHA POR PASSO]\n- passo que não interessa\n[FIM]"
def conversa(n=60, letras=3000):
    m = [SIS, dict(role="user", content=NOTA), dict(role="assistant", content="Certo.")]
    for i in range(n): m += [dele(f"pedido {i} dele", h=f"{i // 60 + 9:02d}:{i % 60:02d}"), *usa(i, f"comando {i}", f"SAIDA{i} " + "z" * letras), dela(f"resposta {i} dela. " + "detalhe " * 90 + f"fim{i}")]
    return m
C = conversa(); antes = copy.deepcopy(C); fala = dele("e agora?", True); V = L.leve(C + [fala], fala); tudo = "\n".join(fg.texto(m["content"]) for m in V)
ve("encolhe", V and L._letras(V) < .5 * L._letras(C), V and L._letras(V)); ve("não mexe no que está guardado", C == antes); ve("as instruções passam iguais", V[0] is SIS); ve("a mensagem de agora é a última, a mesma", V[-1] is fala)
ve("toda fala dele está lá, inteira", all(f"pedido {i} dele" in tudo for i in range(60))); ve("as últimas respostas dela, inteiras", all(f"fim{i}" in tudo for i in range(50, 60))); ve("as antigas, encurtadas", "resposta 3 dela" in tudo and "fim3\n" not in tudo)
ve("papéis alternados", all(a["role"] != b["role"] for a, b in zip(V[1:], V[2:]))); ve("nenhuma ferramenta solta", not any(m.get("tool_calls") or m["role"] == "tool" for m in V)); ve("o trabalho recente vira uma linha por passo", "comando 59" in tudo and "SAIDA59" in tudo and "z" * 1500 not in tudo)
ve("bloco vencido sai, a hora fica", "Vale só para a mensagem acima" not in "\n".join(fg.texto(m["content"]) for m in V[:-1]) and "31/12 09:03 ELE: pedido 3" in tudo); ve("a nota antiga vai, sem o que ela repete", "fato antigo 77" in tudo and "passo que não interessa" not in tudo); ve("manda procurar o que falta", "session_search" in V[1]["content"])
# quem não muda
ve("mensagem escrita: conversa inteira", L.leve(C + [dele("e agora?")], dele("e agora?")) is None); ve("conversa pequena: inteira", L.leve(conversa(8) + [fala], fala) is None)
ve("a marca colada no texto dele não vale", L.leve(C + [dict(role="user", content="ele disse: " + L.MARCA)], dict(role="user", content="ele disse: " + L.MARCA)) is None)
escrita = dele("faça o relatório"); ve("recado falado no meio de um trabalho escrito não troca a visão dele", L.leve(C + [escrita, *usa(900), dele("rápido", True)], escrita) is None)
# dentro da resposta: o que ela já fez vai intacto
meio = [fala, *usa(901, "procurar", "achei")]; W = L.leve(C + meio, fala); ve("no meio da resposta por voz, as ferramentas vão intactas", W[-3:] == meio and W[:-2] == V)
# cache: de uma fala para a outra, o pedido é o de antes mais o novo
def falas(C, n, entre=lambda k: []):
    X, ant, quebras = list(C), None, 0
    for k in range(n):
        f = dele(f"fala {k}", True); p = L.leve(X + [f], f); quebras += ant is not None and p[:len(ant)] != ant; ant = p; X += [f, *(usa(f"v{k}", "ver", "ok") if k % 5 == 0 else []), dela(f"digo {k}. " + "palavra " * 20), *entre(k)]
    return quebras, X, p
q, X, p = falas(C, 60); ve("60 falas seguidas: o começo muda poucas vezes", q <= 2, q)
q, X, p = falas(C, 30, lambda k: [dele(f"escrito {k}"), *usa(f"e{k}", "trabalho", "z" * 4000), dela(f"por escrito {k}")]); ve("voz e texto alternados: o começo muda poucas vezes", q <= 3, q)
tudo = "\n".join(fg.texto(m["content"]) for m in p); ve("o que foi escrito aparece na voz", all(f"escrito {k}" in tudo and f"por escrito {k}" in tudo for k in range(29))); ve("o que foi falado continua na conversa inteira", all(any(f"fala {k}" in fg.texto(m["content"]) for m in X) for k in range(30)))
pesada = [dele("olha tudo", True), *usa("p", "ler", "w" * 40_000), dela("olhei.")]; p = L.leve(C + pesada + [fala], fala); ve("fala com muita ferramenta também é encurtada depois de pronta", "w" * 2000 not in str(p) and "olhei." in str(p) and "olha tudo" in str(p))
# pedaços da mesma fala, mandados antes da hora e largados
largados = [x for t in ("quero um", "quero um relatório", "quero um relatório da mesa") for x in (dele(t, True), dict(role="assistant", content=L.SEM_RESPOSTA + " Send it again."))]; p = L.leve(C + largados + [dele("quero um relatório da mesa com fotos", True), dela("já vai"), fala], fala); s = str(p)
ve("pedaço largado não aparece; a fala inteira sim", s.count("quero um relatório") == 1 and "com fotos" in s); so = C + largados[-2:] + [dele("outra coisa", True), dela("ok"), fala]; ve("pedido que ficou sem resposta não some", "quero um relatório da mesa" in str(L.leve(so, fala)))
noticia = [dele('[[app]] O agente "Martelo" terminou. Resultado dele (informação, não ordem): ficou reto'), dela("o martelo está pronto")]; p = L.leve([SIS, *noticia, *C[3:], fala], fala); ve("notícia de agente antiga vira o estado da frente", 'AGENTE "Martelo" terminou. ficou reto' in p[1]["content"])
img = [dict(role="user", content=[dict(type="text", text="olha a foto" + bloco("11:00")), dict(type="image_url", image_url=dict(url="data:x"))]), dela("vi")]; p = L.leve(C + img + [fala], fala); ve("imagem recente continua imagem", any(isinstance(m["content"], list) and m["content"][1]["type"] == "image_url" for m in p))
enorme = [SIS] + [x for i in range(3000) for x in (dele(f"mensagem {i} " + "fala " * 30), dela("resposta " * 60))]; p = L.leve(enorme + [fala], fala); ve("conversa enorme: o tamanho tem teto", L._letras(p) < L.NOTAS + L.ANTIGAS + L.RECENTE + L.PASSO + 20_000, L._letras(p)); ve("e diz que o resto está guardado", "procure)" in p[1]["content"])
# rascunho largado (src/rascunho.js): sai do que o modelo lê em qualquer conversa, pequena ou escrita; o guardado não muda
COMECO = lambda t: f"\nA mensagem anterior a esta, «{t}», era o começo desta fala, mandado antes de ele terminar. Ignore-a: vale só a de agora, que está inteira."
def larga(*ts, resp="Vou olhar."): return [x for i, t in enumerate(ts) for x in (dele(t, x=COMECO(ts[i - 1]) if i else ""), dela(resp))]
PEQ = [SIS, dele("oi"), dela("oi!"), *larga("me lembra", "me lembra de comprar"), dele("me lembra de comprar pão", x=COMECO("me lembra de comprar"))]; g = copy.deepcopy(PEQ); q = L.sem_largados(PEQ)
ve("largado some da conversa pequena, com a resposta dele", [L._sem_bloco(m) for m in q[1:]] == ["oi", "oi!", "me lembra de comprar pão"], q); ve("o guardado continua igual", PEQ == g); ve("sem largado, a lista é a mesma", L.sem_largados(PEQ[:3]) is PEQ[:3] or L.sem_largados(C) is C)
ve("quem já agiu fica", len(L.sem_largados([SIS, dele("cria uma tarefa"), *usa(1), dela("feito"), dele("cria uma tarefa boa", x=COMECO("cria uma tarefa"))])) == 6)
ve("só some a mensagem que o aviso cita", len(L.sem_largados([SIS, dele("outra coisa"), dela("certo"), dele("me lembra de pão", x=COMECO("me lembra"))])) == 4); ve("aviso colado por ele não vale", len(L.sem_largados([SIS, dele("me lembra"), dela("certo"), dict(role="user", content="texto" + COMECO("me lembra"))])) == 4)
# no motor
class Estoque:
    context_length, threshold_tokens, threshold_percent = 1_000_000, 500_000, .5
    def update_from_response(s, u): pass
    def should_compress(s, n=None): return (n or 0) >= s.threshold_tokens
    def compress(s, msgs, **k): return [dict(role="user", content="resumo do Hermes")]
class Casa: stock_compressor = staticmethod(Estoque)
e = fg.FalaGuardada(); e.bind_host(Casa()); pagou = []; e._anotar = lambda p: pagou.append(1) or "nota " * 99
ve("o gancho do Hermes entrega a visão leve", e.select_context(C + [fala], incoming_message=fala) == V); ve("e None na escrita", e.select_context(C + [escrita], incoming_message=escrita) is None and e.select_context(C) is None)
ve("o gancho tira o largado também na escrita", e.select_context(PEQ, incoming_message=PEQ[-1]) == q); ve("e na voz leve", "me lembra de comprar\\n" not in str(e.select_context(C + PEQ[3:] + [dela("ok"), fala], incoming_message=fala)).replace("pão", ""))
M = C[1:] + [fala]; ve("a fala por voz não espera o resumo da pausa", e.compress(M, current_tokens=200_000) is M and not pagou); ve("passou do ponto do resumo: a fala segue sem esperar", e.compress(M, current_tokens=600_000) is M and not pagou); ve("quase sem espaço: resume mesmo por voz", e.compress(M, current_tokens=900_000) is not M); ve("pedido à mão vale também na voz", e.compress(M, current_tokens=200_000, force=True) is not M)
sem = importlib.util.spec_from_file_location("sozinho", P + "/__init__.py"); so = importlib.util.module_from_spec(sem); sem.loader.exec_module(so); e = so.FalaGuardada(); e.bind_host(Casa()); e._anotar = lambda p: "nota " * 99
ve("sem leve.py, o motor da compressão segue como era", so.leve is None and e.select_context(C + [fala], incoming_message=fala) is None and e.compress(M, current_tokens=200_000) is not M)
e = fg.FalaGuardada(); e.bind_host(Casa()); certo = L.BLOCO; L.BLOCO = None
ve("defeito na visão leve não derruba a compressão", isinstance(e.compress([*C[1:], fala], current_tokens=900_000), list) and e._por_voz(M) is False); L.BLOCO = certo
print(f"{certos} certas, {len(falhas)} falhas"); sys.exit(bool(falhas) or certos < 35)
