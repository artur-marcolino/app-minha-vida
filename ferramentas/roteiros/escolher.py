"""Que roteiros do emulador esta mudança pede.   escolher.py <base>
1. O da própria função: roteiro novo roda inteiro; num que já existia, só os pedaços mexidos.
2. Tocou em aprovação, login, dados ou atualização: também os gerais dessa área. O resto fica para a madrugada (docs/nativo/FUNCOES.md diz por quê).
Conta o que mudou desde a base, dentro e fora de commit. Escreve em stdout "<roteiro.py> <pedaços ou *>"; a explicação vai para stderr."""
import os, re, subprocess, sys
AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.dirname(os.path.dirname(AQUI)); base = sys.argv[1]
# área: (caminhos, palavras nas linhas mexidas de qualquer código, roteiros). Na dúvida, ponha: sobrar custa minutos, faltar custa um dia
AREAS = {
    'aprovação': (r'/avisos/|dados/Agentes|novo/chat/\w*(Pedido|Agente)|src/(avisos|push|rami)\.js|public/sw\.js', r'[Aa]prova(r|do|cao|ção)?\b|responder(Agente)?\(', {'avisos': '*', 'novo_chat': ['aprovar', 'agentes']}),
    'login': (r'dados/(Sessao|Google)|/TelaEntrar|/MainActivity', r'/auth/|\bmv_s\b', {'novo_chat': ['conta'], 'sistema': ['sessao_vencida', 'login_com_o_app_fora_da_memoria']}),
    'dados': (r'dados/(Http|Mv|Armazem)|nucleo/(Sincronia|Merge3|Json)\.kt|src/(store|bank|local)\.js|src/shared/|servidor/(index|banco)\.mjs|^migrations/', None, {'novo_inteiro': ['semrede'], 'sistema': ['por_cima', 'restaurar', 'enviar_com_o_app_fechado']}),
    # biblioteca, permissão e empacotamento mudam o app inteiro sem mexer em tela nenhuma
    'atualização': (r'dados/Atualizacao|AndroidManifest|android/novo/src/main/res/|android/(novo/)?build\.gradle|\.pro$|libs\.versions|gradle-wrapper\.properties|servidor/aplicativo\.mjs', None, {'sistema': '*', 'novo_inteiro': ['vaivem', 'semrede']}),
}
# as telas do app de sempre (android/app/.../ui) ficam de fora: só voltam ao celular se o novo for desfeito, e a madrugada as prova
CODIGO = re.compile(r'^(android/(app|nucleo|novo)/(src/(main|comum)/|[^/]*$)|android/[^/]*$|android/gradle/|src/(?!client/)|servidor/|migrations/|public/sw\.js)(?!kotlin/app/minhavida/ui/)')
VERSAO = re.compile(r'\s*(version(Code|Name) =|val (versao|codigo) =)') # trocar só o número não muda o app; o ensaio de atualização o confere
FORA = re.search(r'^FORA="(.*)"', open(f'{RAIZ}/ferramentas/bancada.sh').read(), re.M)[1].split() # não são prova que rode sozinha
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
    quer[r] = '*' if ps == '*' or quer.get(r) == '*' else [*dict.fromkeys([*quer.get(r, []), *ps])]
def pedacos(f, linhas):
    """Os pedaços (o que MV_SO aceita) em que caem as linhas mexidas; '*' se alguma cai fora deles."""
    s = open(f'{RAIZ}/{f}').read(); t = s.split('\n'); fora = False; achei = []
    nomes = {*re.findall(r'^@bloco\ndef (\w+)', s, re.M), *(n for l in re.findall(r'^(?:TODOS|PARTES) = \[(.*?)\]', s, re.M) for n in l.split(', '))}
    for n, _ in linhas:
        i = min(n, len(t)) - 1; i += t[i] == '@bloco'
        while i > 0 and not re.match(r'[^\s#]', t[i]): i -= 1 # a linha sem recuo a que esta pertence
        m = re.match(r"def (\w+)|if quer\('(\w+)'\)", t[i]); n = m and (m[1] or m[2])
        if n and (n in nomes or m[2]): achei.append(n.strip('_'))
        else: fora = True
    return '*' if fora or not achei else [*dict.fromkeys(achei)]
for f, linhas in mudou.items():
    if re.match(r'ferramentas/roteiros/[^/]+\.py$', f) and os.path.exists(f'{RAIZ}/{f}'):
        r = os.path.basename(f)[:-3]
        if r == 'comum': pedir('sistema', '*', 'as peças dos roteiros mudaram')
        elif r in ('novo_comum', 'financas_cena'): pedir('novo_inteiro', ['vaivem', 'semrede'], 'as peças dos roteiros mudaram')
        elif r == 'essencial': diz('  essencial (o app de sempre, só para a volta): fica para a madrugada')
        elif r == 'novo_voz': pedir('novo_voz@voz', pedacos(f, linhas) if subprocess.run(['git', '-C', RAIZ, 'cat-file', '-e', f'{base}:{f}'], capture_output=True).returncode == 0 else '*', 'prova da função') # tem emulador próprio
        elif r not in FORA: pedir(r, pedacos(f, linhas) if subprocess.run(['git', '-C', RAIZ, 'cat-file', '-e', f'{base}:{f}'], capture_output=True).returncode == 0 else '*', 'prova da função')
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
    if not any(re.match(r'android/\w+/src/test/|android/fotos/|tools/test/|ferramentas/roteiros/(?!comum|novo_comum|escolher)', f) for f in mudou): diz('  ATENÇÃO: nenhum teste desta função mudou. Escreva a prova dela e veja-a falhar antes')
