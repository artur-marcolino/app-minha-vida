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
    for i in range(1, n): m += [dict(role="user", content=f"conte o lote {i}", message_uid=f"u{i}"), chama(i, command=f"contar {i}"), volta(i, f"SAIDA{i} " + "folha " * 3000), dict(role="assistant", content=f"lote {i} contado", message_uid=f"a{i}")]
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
gigante = conversa(); gigante[0] = dict(gigante[0], content="x" * 400_000); ve("fala grande demais: deixa para o resumo do Hermes", not fg.montar(gigante, lambda p: NOTA))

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
print(f"certos {certos}, falhas {len(falhas)}"); sys.exit(bool(falhas))
