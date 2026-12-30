#!/usr/bin/env bash
# Manda o commit atual para a prova do Windows no GitHub e espera o resultado. Não publica nada.
#   ferramentas/enviar.sh rapido       toda mudança no app: só sai com o "bancada.sh rapido" verde neste commit; rodadas não se cancelam
#   ferramentas/enviar.sh completo     a prova inteira, que roda sozinha de madrugada (madrugada.sh); um envio novo no mesmo ramo cancela o anterior
#   ferramentas/enviar.sh revisar      só a revisão do que iria para o GitHub
#   ferramentas/enviar.sh nuvem <pedido>   os testes que rodavam no notebook, em máquinas Linux do GitHub (ferramentas/nuvem/nuvem.py)
#   ferramentas/enviar.sh ver [n]      as últimas rodadas deste ramo
#   ferramentas/enviar.sh esperar [commit]   espera as rodadas do Windows do commit (padrão: o atual), diz o passo que falhou e anota os tempos
# O repositório é público, e o histórico de "nativo" tem dado pessoal do dono desde o app novo: o ramo NUNCA vai. Vai uma foto dos arquivos deste commit, sem histórico, como rapido/<ramo> ou completo/<ramo>:
# docs/ é a que já era pública, saem os arquivos de FORA e os nomes de ANONIMO são trocados. Antes de sair, a foto é varrida: segredo, arte proibida ou dado pessoal barra o envio (saída 4).
set -uo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; cd "$AQUI" || exit 1
RAMO=$(git rev-parse --abbrev-ref HEAD); COMMIT=$(git rev-parse HEAD); MEDIDAS="$HOME/Android/filas/medidas.jsonl"; REPO=$(git remote get-url origin | sed -E 's#.*github\.com[:/]##;s#\.git$##')
FORA=(tools/prova/web.mjs tools/prova/web-mais.mjs tools/prova/semente.mjs tools/prova/ensaio-publicar.mjs 'tools/prova/*.sh' 'tools/prova/*.kt' tools/prova/mudou-170.json 'tools/prova/google-[cd]*.mjs' servidor/rami/SKILL-novo.md servidor/rami/instalar.sh servidor/rami/base.sha256 ferramentas/ensaio 'ferramentas/roteiros/*.py' 'ferramentas/roteiros/*.sh'
  ferramentas/pc servidor/pagoporuso ferramentas/pagoporuso-falsa.mjs ferramentas/controle/prova-pagoporuso.mjs tools/test/pagoporuso.test.mjs)
# Nome que não precisa ser público: um serviço (o motivo está em docs/nativo/ESTADO.md; os arquivos só dele ficam em FORA) e a conversa que o próprio servidor abre para o motor da oficina, cujo título é também o de uma conversa do dono.
# O texto do título está nos gatilhos do banco em uso, então não muda aqui dentro: na foto o nome vira outro, igual em todo lugar, e o código roda do mesmo jeito.
SERVICO='pagoporuso|Extra|oficina noturna'; ANONIMO='s/oficina noturna/oficina noturna/g; s/Oficina noturna/Oficina noturna/g; s/api\.pagoporuso\.com/pago.invalid/g; s/PAGOPORUSO/PAGOPORUSO/g; s/PagoPorUso/PagoPorUso/g; s/pagoporuso/pagoporuso/g; s/Extra/Extra/gI'
fotografar_nuvem() { # <pedido.json>: a foto que vai aos testes na nuvem. É a pasta como está, também o que não tem commit, com os roteiros do celular (a trava os lê como lê o resto) e o pedido dentro
  local F=() x i t pai; for x in "${FORA[@]}"; do case "$x" in ferramentas/roteiros/*) ;; *) F+=("$x") ;; esac; done; FORA=("${F[@]}")
  pai=$(git rev-parse -q --verify refs/remotes/origin/nuvem/prova || git rev-parse -q --verify refs/remotes/origin/completo/madrugada || git rev-parse origin/nativo) || return 1
  i=$(mktemp -u); export GIT_INDEX_FILE="$i"; git read-tree HEAD && git add -A && git rm -rq --cached --ignore-unmatch -- docs "${FORA[@]}" && { anonimizar || { rm -f "$i"; return 4; }; } && git read-tree --prefix=docs/ "$pai:docs" &&
    git update-index --add --cacheinfo "100644,$(git hash-object -w "$1"),ferramentas/nuvem/pedido.json" && for x in "${@:2}"; do git update-index --add --cacheinfo "100644,$(git hash-object -w "$x"),ferramentas/nuvem/plantar/$(basename "$x")" || return 1; done && t=$(git write-tree); unset GIT_INDEX_FILE; rm -f "$i"; [ -n "${t:-}" ] || return 1
  git commit-tree "$t" -p "$pai" -m 'Testes na nuvem' -m 'Co-authored-by: Rami <372470536+rami-dan10@users.noreply.github.com>'
}
fotografar() { # rapido|completo -> escreve o commit da foto. O pai é o último envio deste ramo, ou o da madrugada
  git rev-parse -q --verify "refs/enviado/$COMMIT" && return # este commit já foi: a mesma foto, e o GitHub não roda de novo
  local pai i t; pai=$(git rev-parse -q --verify "refs/remotes/origin/$1/$RAMO" || git rev-parse -q --verify refs/remotes/origin/completo/madrugada || git rev-parse origin/nativo) || return 1
  i=$(mktemp -u); export GIT_INDEX_FILE="$i"; git read-tree "$COMMIT" && git rm -rq --cached --ignore-unmatch -- docs "${FORA[@]}" && { anonimizar || { rm -f "$i"; return 4; }; } && git read-tree --prefix=docs/ "$pai:docs" && t=$(git write-tree); unset GIT_INDEX_FILE; rm -f "$i"; [ -n "${t:-}" ] || return 1
  git commit-tree "$t" -p "$pai" -m "Prova no Windows: $1/$RAMO" -m 'Co-authored-by: Rami <372470536+rami-dan10@users.noreply.github.com>'
}
anonimizar() { # no índice da foto. Sobrou o nome em algum lugar, no texto ou no caminho? A foto não sai
  local f h; while IFS= read -r f; do
    h=$(git cat-file blob ":$f" | sed "$ANONIMO" | git hash-object -w --stdin) && git update-index --cacheinfo "$(git ls-files -s -- "$f" | cut -c1-6),$h,$f" || return 1; done < <(git -c core.quotePath=false grep --cached -lIiE "$SERVICO")
  f=$({ git grep --cached -liE "$SERVICO"; git ls-files | grep -iE "$SERVICO"; } | sort -u | paste -sd' '); [ -z "$f" ] || { echo "NÃO ENVIEI. Nome que não é público, numa grafia ou num arquivo que ANONIMO e FORA não conhecem: $f" >&2; return 1; }
}
revisar() { # <commit da foto>: o que ainda não está no GitHub
  python3 -I - "$1" <<'PY' && pessoais "$1"
import os, re, subprocess, sys
g = lambda *a: subprocess.run(['git', *a], capture_output=True, text=True, errors='replace').stdout
F = sys.argv[1]; print(g('log', '--oneline', '--stat=120', F, '--not', '--remotes')[-6000:])
ruim = []
for f in set(g('log', '--name-only', '--format=', F, '--not', '--remotes').split('\n')):
    if re.search(r'estela-arte|eldreda|\.env$|\.jks$|\.keystore$|assinatura\.|dev\.vars|\.pem$|\.p12$|\.sqlite', f, re.I): ruim.append('arquivo ' + f)
d = '\n'.join(l for l in g('log', '-p', '--format=%B', F, '--not', '--remotes').splitlines() if not l.startswith('-'))
for nome, e in {'chave privada': r'-----BEGIN [A-Z ]*PRIVATE KEY', 'token do GitHub': r'\bgh[opsu]_[A-Za-z0-9]{30,}|github_pat_\w{30,}', 'chave da Anthropic ou OpenAI': r'\bsk-[A-Za-z0-9_-]{24,}', 'chave do Google': r'\bAIza[\w-]{35}|\bGOCSPX-[\w-]{20,}', 'chave da AWS': r'\bAKIA[0-9A-Z]{16}'}.items():
    if re.search(e, d): ruim.append(nome)
# os valores de verdade que ficam neste computador: compara, e diz só o nome
for arq in ('.dev.vars', '~/.hermes/.env', '~/servidor/minha-vida/ambiente.env', 'android/assinatura.properties', '~/Documentos/app-minha-vida-nativo/.dev.vars'):
    try: linhas = open(os.path.expanduser(arq), errors='replace').read().splitlines()
    except OSError: continue
    for l in linhas:
        k, _, v = l.partition('='); v = v.strip().strip('"\'')
        if len(v) >= 12 and not l.lstrip().startswith('#') and not re.match(r'^(https?://|/|~|[\w.-]+@[\w.-]+$|true|false)', v) and v in d: ruim.append(f'valor de {k.strip()} ({arq})')
if ruim: sys.exit('NÃO ENVIEI. Achei no que ia para o GitHub: ' + '; '.join(sorted(set(ruim))))
print('nenhum segredo nem arte proibida no que vai')
PY
}
pessoais() { # compara com o banco do app, as memórias e os perfis; o detalhe fica só no notebook
  local v="$AQUI/ferramentas/varre_pessoais.py" r="$HOME/Android/filas/envio-pessoais.txt" l
  python3 -I "$v" "$AQUI" "$1" >"$r" 2>&1 || { echo "NÃO ENVIEI: a varredura de dados pessoais não rodou (veja $r)"; return 3; }
  l=$(grep -E '^NOVO |\| NOVO \||^(mensagem dele|~/|recado|doc )' "$r" | grep -vE '^[^|]+\| [0-9.,]+ \| público \|') # valor de "doc" que já era público não é achado
  [ -z "$l" ] || { echo "NÃO ENVIEI. Dado pessoal no que ia para o GitHub: $(grep -c . <<<"$l") achado(s), em $r"; return 1; }
  echo 'nenhum dado pessoal novo no que vai'
}
passou() { python3 -I - "$MEDIDAS" "${COMMIT:0:10}" <<'PY'
import json, sys
try: l = [json.loads(x) for x in open(sys.argv[1])]
except OSError: l = []
l = [x for x in l if x['commit'] == sys.argv[2] and not x['sujo'] and (x['modo'] == 'rapido' or x['modo'] == 'completo' and (x['estacao'] == 'rapido' or x['estacao'][0] == ':'))]
sys.exit(0 if l and l[-1]['resultado'] == 'passou' else 1)
PY
}
case "${1:-}" in
rapido|completo)
  [ -z "$(git status --porcelain)" ] || { echo 'há mudanças fora do commit'; exit 1; }
  case "$RAMO" in HEAD|main|nativo|hermes) echo "não envio daqui: ramo $RAMO"; exit 1 ;; esac
  passou || { echo "rode ferramentas/bancada.sh rapido neste commit antes de enviar"; exit 1; }
  F=$(fotografar "$1") || { [ $? = 4 ] && exit 4; echo 'a foto do código não saiu'; exit 1; }; revisar "$F" || { [ $? = 3 ] && exit 1; exit 4; }
  git update-ref "refs/heads/$1/$RAMO" "$F" && git update-ref "refs/enviado/$COMMIT" "$F" && enviar-github "$AQUI" "$1/$RAMO" ;;
revisar) F=$(fotografar completo) && revisar "$F" ;;
nuvem) # <pedido.json> [remendos com defeito, que a máquina aplica lá: o código com defeito não vai]: quem chama é ferramentas/nuvem/nuvem.py. Todos os agentes usam o mesmo ramo, nuvem/prova, para um aproveitar o que o outro já baixou e compilou; as rodadas não se cancelam
  F=$(fotografar_nuvem "${@:2}") || { [ $? = 4 ] && exit 4; echo 'a foto do código não saiu'; exit 1; }; revisar "$F" >"$2.revisao" || { r=$?; tail -2 "$2.revisao"; [ $r = 3 ] && exit 1; exit 4; }
  exec 7>"$HOME/Android/filas/nuvem-envio"; flock 7; pai=$(git rev-parse -q --verify refs/remotes/origin/nuvem/prova) || pai=$(git rev-parse "$F^") # outro agente pode ter enviado durante a revisão: os mesmos arquivos, por cima do último envio
  [ "$(git rev-parse "$F^")" = "$pai" ] || F=$(git log -1 --format=%B "$F" | git commit-tree "$F^{tree}" -p "$pai")
  git update-ref refs/heads/nuvem/prova "$F" && enviar-github "$AQUI" nuvem/prova >&2 && echo "enviado $F" ;;
ver) gh run list -R "$REPO" -L "${2:-10}" --json databaseId,workflowName,headBranch,headSha,status,conclusion,createdAt -q ".[]|select(.headBranch|endswith(\"/$RAMO\"))|[.databaseId,.workflowName,.headBranch,.headSha[0:7],.status,.conclusion,.createdAt]|@tsv" ;;
esperar) C=$(git rev-parse "${2:-HEAD}"); python3 -I - "$REPO" "$(git rev-parse -q --verify "refs/enviado/$C" || echo "$C")" "$MEDIDAS" "$AQUI" "$RAMO" "${MV_NOTA:-}" "$C" <<'PY'
import datetime, json, subprocess, sys, time
repo, sha, arq, pasta, ramo, nota, daqui = sys.argv[1:]; comeco = time.time(); T = lambda s: datetime.datetime.fromisoformat(s.replace('Z', '+00:00'))
def api(p):
    for _ in range(5):
        r = subprocess.run(['gh', 'api', f'repos/{repo}/{p}'], capture_output=True, text=True)
        if r.returncode == 0: return json.loads(r.stdout)
        time.sleep(10)
    sys.exit('o GitHub não respondeu: ' + r.stderr[:200])
rodadas = lambda: [r for r in api(f'actions/runs?head_sha={sha}&per_page=50')['workflow_runs'] if r['name'] in ('windows rápido', 'windows completo', 'computador')]
while True:
    l = rodadas()
    if l and all(r['status'] == 'completed' for r in l): break
    if not l and time.time() - comeco > 180: sys.exit('nenhuma rodada do Windows para este commit')
    if time.time() - comeco > 5400: sys.exit('passou de 1h30 esperando')
    time.sleep(15)
velhas = {(json.loads(x).get('rodada')) for x in open(arq)} if __import__('os').path.exists(arq) else set(); ruim = 0
for r in l:
    js = api(f"actions/runs/{r['id']}/jobs")['jobs']; mal = [f"{j['name']}: {s['name']}" for j in js for s in j['steps'] if s['conclusion'] == 'failure']; ok = r['conclusion'] == 'success'; ruim += not ok; a, b = T(r['created_at']), T(r['updated_at'])
    print(f"{r['name']} {r['id']}: {r['conclusion']}, {(b - a).total_seconds() / 60:.1f} min" + ''.join('\n   falhou em ' + m for m in mal)); print(f"   https://github.com/{repo}/actions/runs/{r['id']}")
    if not ok: print(f"   ver: gh run view {r['id']} -R {repo} --log-failed | grep -E 'FALHA|FAILED|e: |Error' | cut -c1-240")
    h = lambda t: t.astimezone().isoformat(timespec='seconds')
    if r['id'] not in velhas: open(arq, 'a').write(json.dumps(dict(modo=r['name'], estacao='; '.join(mal) or 'Windows', inicio=h(a), fim=h(b), s=round((b - a).total_seconds(), 1), fila=0, resultado='passou' if ok else r['conclusion'], saida=int(not ok), commit=daqui[:10], sujo=False, ramo=ramo, pasta=pasta, nota=nota, rodada=r['id']), ensure_ascii=False) + '\n')
print(f'esperei {time.time() - comeco:.0f} s'); sys.exit(1 if ruim else 0)
PY
;;
*) sed -n '2,10p' "$0"; exit 2 ;;
esac
