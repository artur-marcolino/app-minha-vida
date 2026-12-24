#!/usr/bin/env bash
# Manda o commit atual para a prova do Windows no GitHub e espera o resultado. Não publica nada.
#   ferramentas/enviar.sh rapido       a cada função: só sai com o "bancada.sh rapido" verde neste commit; rodadas não se cancelam
#   ferramentas/enviar.sh completo     antes de publicar: a prova inteira; um envio novo no mesmo ramo cancela o anterior
#   ferramentas/enviar.sh revisar      só a revisão do que iria para o GitHub
#   ferramentas/enviar.sh ver [n]      as últimas rodadas deste ramo
#   ferramentas/enviar.sh esperar [commit]   espera as rodadas do Windows do commit (padrão: o atual), diz o passo que falhou e anota os tempos
# O ramo vai como rapido/<ramo> ou completo/<ramo>. O repositório é público: antes de sair, mostra o que vai e barra segredo e arte proibida.
set -uo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"; cd "$AQUI" || exit 1
RAMO=$(git rev-parse --abbrev-ref HEAD); COMMIT=$(git rev-parse HEAD); MEDIDAS="$HOME/Android/filas/medidas.jsonl"; REPO=$(git remote get-url origin | sed -E 's#.*github\.com[:/]##;s#\.git$##')
revisar() { # o que ainda não está no GitHub
  python3 -I - <<'PY'
import os, re, subprocess, sys
g = lambda *a: subprocess.run(['git', *a], capture_output=True, text=True, errors='replace').stdout
novos = g('rev-list', 'HEAD', '--not', '--remotes').split(); print(g('log', '--oneline', '--stat=120', 'HEAD', '--not', '--remotes')[-6000:] or 'nada novo para o GitHub: só o nome do ramo')
if not novos: sys.exit(0)
ruim = []
for f in set(g('log', '--name-only', '--format=', 'HEAD', '--not', '--remotes').split('\n')):
    if re.search(r'estela-arte|eldreda|\.env$|\.jks$|\.keystore$|assinatura\.|dev\.vars|\.pem$|\.p12$|\.sqlite', f, re.I): ruim.append('arquivo ' + f)
d = '\n'.join(l for l in g('log', '-p', '--format=%B', 'HEAD', '--not', '--remotes').splitlines() if not l.startswith('-'))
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
  if [ "$1" = rapido ]; then base=$(git rev-parse -q --verify "origin/rapido/$RAMO" || git merge-base HEAD nativo-avisos)
    for r in $(python3 -I ferramentas/roteiros/quais.py "$base" --sufixo .ps1); do grep -qx "${r%.ps1}" ferramentas/roteiros/ATUAL || echo "aviso: ${r%.ps1} também toca no que mudou e não está em ATUAL; fica para a prova completa"; done; fi
  revisar || exit 1
  git update-ref "refs/heads/$1/$RAMO" "$COMMIT" && enviar-github "$AQUI" "$1/$RAMO" ;;
revisar) revisar ;;
ver) gh run list -R "$REPO" -L "${2:-10}" --json databaseId,workflowName,headBranch,headSha,status,conclusion,createdAt -q ".[]|select(.headBranch|endswith(\"$RAMO\"))|[.databaseId,.workflowName,.headBranch,.headSha[0:7],.status,.conclusion,.createdAt]|@tsv" ;;
esperar) python3 -I - "$REPO" "$(git rev-parse "${2:-HEAD}")" "$MEDIDAS" "$AQUI" "$RAMO" "${MV_NOTA:-}" <<'PY'
import datetime, json, subprocess, sys, time
repo, sha, arq, pasta, ramo, nota = sys.argv[1:]; comeco = time.time(); T = lambda s: datetime.datetime.fromisoformat(s.replace('Z', '+00:00'))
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
    if r['id'] not in velhas: open(arq, 'a').write(json.dumps(dict(modo=r['name'], estacao='; '.join(mal) or 'Windows', inicio=h(a), fim=h(b), s=round((b - a).total_seconds(), 1), fila=0, resultado='passou' if ok else r['conclusion'], saida=int(not ok), commit=sha[:10], sujo=False, ramo=ramo, pasta=pasta, nota=nota, rodada=r['id']), ensure_ascii=False) + '\n')
print(f'esperei {time.time() - comeco:.0f} s'); sys.exit(1 if ruim else 0)
PY
;;
*) sed -n '2,9p' "$0"; exit 2 ;;
esac
