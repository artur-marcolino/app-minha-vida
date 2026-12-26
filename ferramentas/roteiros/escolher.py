"""Que roteiros do emulador esta mudança pede.   escolher.py <base>
1. O da própria função: roteiro novo roda inteiro; num que já existia, só os pedaços mexidos.
2. Tocou em aprovação, login, dados ou atualização: também os gerais dessa área. O resto fica para a madrugada (docs/nativo/FUNCOES.md diz por quê).
Conta o que mudou desde a base, dentro e fora de commit. Escreve em stdout "<roteiro.py> <pedaços ou *>"; a explicação vai para stderr."""
import os, re, subprocess, sys
AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); base = sys.argv[1]
# área: (caminhos, palavras nas linhas mexidas de qualquer código, roteiros). Na dúvida, ponha: sobrar custa minutos, faltar custa um dia
AREAS = {
    'aprovação': (r'/avisos/|dados/Agentes|RamiAgentes|ConversaPedido|src/(avisos|push|rami)\.js|public/sw\.js', r'[Aa]prova(r|do|cao|ção)?\b|responder(Agente)?\(', {'avisos': '*', 'agentes': '*'}),
    'login': (r'dados/(Sessao|Google)|telas/Entrar|/MainActivity', r'/auth/|\bmv_s\b', {'essencial': '*', 'sistema': ['login_pelo_navegador'], 'vaivem': ['sessao_vencida', 'sair_da_conta', 'login_com_o_app_fora_da_memoria']}),
    'dados': (r'dados/(Http|Mv|Armazem)|nucleo/(Sincronia|Merge3|Json)\.kt|src/(store|bank|local)\.js|src/shared/|servidor/(index|banco)\.mjs|^migrations/', None, {'essencial': '*', 'sistema': ['enviar_com_o_app_fechado'], 'vaivem': ['rede_cai_e_volta', 'por_cima', 'sair_da_conta']}),
    # biblioteca, permissão e empacotamento mudam o app inteiro sem mexer em tela nenhuma
    'atualização': (r'dados/Atualizacao|AndroidManifest|android/app/src/main/res/|android/(app/)?build\.gradle|\.pro$|libs\.versions|gradle-wrapper\.properties|servidor/aplicativo\.mjs', None, {'essencial': '*', 'sistema': '*', 'vaivem': ['por_cima']}),
}
CODIGO = re.compile(r'^(android/(app|nucleo)/(src/main/|[^/]*$)|android/[^/]*$|android/gradle/|src/(?!client/)|servidor/|migrations/|public/sw\.js)')
INTEIROS = {'essencial', 'agenda', 'agentes', 'habitos', 'plano'} # curtos, e um pedaço continua o outro
VERSAO = re.compile(r'\s*(version(Code|Name) =|val (versao|codigo) =)') # trocar só o número não muda o app; o ensaio de atualização o confere
diz = lambda *a: print(*a, file=sys.stderr)
git = lambda *x: subprocess.run(['git', '-C', RAIZ, *x], capture_output=True, text=True, check=True).stdout
mudou, f, n = {}, None, 0 # arquivo -> [(linha na versão de agora, texto)]
for l in git('diff', '-U0', '--no-renames', base, '--').split('\n'):
    if l.startswith('--- '): f = l[6:] if l.startswith('--- a/') else None
    elif l.startswith('+++ '): f = l[6:] if l.startswith('+++ b/') else f; mudou.setdefault(f, [])
    elif l.startswith('@@'): n = int(re.search(r'\+(\d+)', l)[1])
    elif l[:1] in ('+', '-') and f: mudou[f].append((n, l[1:])); n += l[0] == '+'
quer, motivo = {}, {}
def pedir(r, ps, por):
    motivo.setdefault(r, []).append(por)
    quer[r] = '*' if ps == '*' or r in INTEIROS or quer.get(r) == '*' else [*dict.fromkeys([*quer.get(r, []), *ps])]
def pedacos(f, linhas):
    """Os @bloco em que caem as linhas mexidas; '*' se alguma cai fora deles."""
    t = open(f'{RAIZ}/{f}').read().split('\n'); fora = False; achei = []
    for n, _ in linhas:
        dono = next((i for i in range(min(n, len(t)) - 1, -1, -1) if re.match(r'def |@bloco|fim\(', t[i])), None)
        if dono is not None and t[dono] == '@bloco': dono += 1
        if dono and t[dono].startswith('def ') and t[dono - 1] == '@bloco': achei.append(re.match(r'def (\w+)', t[dono])[1])
        else: fora = True
    return '*' if fora or not achei else [*dict.fromkeys(achei)]
for f, linhas in mudou.items():
    if re.match(r'ferramentas/roteiros/[^/]+\.py$', f) and os.path.exists(f'{RAIZ}/{f}'):
        r = os.path.basename(f)[:-3]
        if r == 'comum': pedir('essencial', '*', 'as peças dos roteiros mudaram')
        elif r == 'voz': pedir('voz@voz', pedacos(f, linhas) if subprocess.run(['git', '-C', RAIZ, 'cat-file', '-e', f'{base}:{f}'], capture_output=True).returncode == 0 else '*', 'prova da função') # tem emulador próprio
        elif r != 'escolher': pedir(r, pedacos(f, linhas) if subprocess.run(['git', '-C', RAIZ, 'cat-file', '-e', f'{base}:{f}'], capture_output=True).returncode == 0 else '*', 'prova da função')
areas = []
for area, (onde, palavras, roteiros) in AREAS.items():
    por = [f for f, ls in mudou.items() if CODIGO.match(f) and any(not VERSAO.match(t) and (re.search(onde, f) or palavras and f.endswith(('.kt', '.js', '.mjs')) and re.search(palavras, t)) for _, t in ls)]
    if por:
        areas.append(area)
        for r, ps in roteiros.items(): pedir(r, ps, f'área {area}')
        diz(f'  área {area}: ' + ', '.join(os.path.basename(x) for x in por[:5]))
if 'aprovação' in areas and any('/avisos/' in f and f.startswith('android/app/') for f in mudou) or 'ferramentas/roteiros/trancado.py' in mudou:
    quer.pop('trancado', None); quer['trancado@11'] = '*'; motivo['trancado@11'] = ['tela de bloqueio, no Android 11'] # foi lá que o defeito de verdade apareceu
for r in sorted(quer, key=lambda r: ('@' in r, 'prova da função' not in motivo[r], r)): # a prova própria primeiro: é onde o erro costuma estar
    print(r.replace('@', '.py@') if '@' in r else r + '.py', quer[r] if quer[r] == '*' else ','.join(quer[r])); diz(f"  {r}: {'inteiro' if quer[r] == '*' else ', '.join(quer[r])} ({'; '.join(dict.fromkeys(motivo[r]))})")
if any(CODIGO.match(f) or f.startswith(('src/client/', 'android/desktop/src/main/')) for f in mudou):
    if not areas: diz('  nenhuma área crítica: do emulador, só a prova da função')
    if not any(re.match(r'android/\w+/src/test/|android/fotos/|tools/test/|ferramentas/roteiros/(?!comum|escolher)', f) for f in mudou): diz('  ATENÇÃO: nenhum teste desta função mudou. Escreva a prova dela e veja-a falhar antes')
