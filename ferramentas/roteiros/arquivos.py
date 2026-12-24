"""Arquivos de ida e volta com o Android: o que a Rami manda (ver, compartilhar, salvar, ficar em Downloads), a câmera, as fotos, tocar um áudio, ouvir a resposta e restaurar uma cópia."""
from comum import *
SALVOS = '/sdcard/Download'

@bloco
def recebidos():
    ok('abre', abrir(limpo=True)); adb('shell', f"rm -rf '{SALVOS}/Minha Vida' {SALVOS}/relatorio* {SALVOS}/gastos*"); tocar('Rami'); mandar('me manda um arquivo'); fechar_teclado(); ok('os arquivos chegam', espera('.csv', 25)); time.sleep(2); foto('01-cartoes'); ok('a imagem carrega', not tem('Não consegui carregar a imagem'))
    nome = re.search(r'([\w-]+\.csv)', ver())[1]; tocar(nome); time.sleep(2); foto('02-tabela'); ok('abre a tabela dentro do app', tem('Compartilhar') and tem('Salvar')); tocar('Compartilhar'); ok('compartilhar abre a escolha do Android', ate(lambda: re.search('intentresolver|ResolverActivity|ChooserActivity', foco()), 12), foco()); voltar(); time.sleep(1)
    ok('fica uma cópia em Downloads/Minha Vida', ate(lambda: int(adb('shell', f"cat '{SALVOS}/Minha Vida/{nome}' 2>/dev/null | wc -c").strip() or 0) > 10, 8)); tocar('Salvar'); ok('salvar abre o lugar', ate(lambda: 'documentsui' in foco(), 12), foco()); time.sleep(1.5); tocar('SAVE') if tem('SAVE') else tocar('Save'); ok('e confirma', espera('Arquivo salvo', 10)); foto('03-salvo')
    voltar(); ok('fecha e volta à conversa', espera('Fale com a Rami'))
@bloco
def fotos():
    # uma foto grande na galeria
    from PIL import Image
    p = f'{FOTOS}/grande.jpg'; Image.effect_noise((3200, 2400), 60).convert('RGB').save(p, quality=92); adb('push', p, '/sdcard/Pictures/prova-grande.jpg'); adb('shell', 'content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(2)
    tocar('Anexar'); tocar('Fotos e vídeos'); ok('abre as fotos do Android', ate(lambda: PACOTE not in foco() or 'hoto' in ver(), 12), foco()); time.sleep(2.5); foto('04-galeria'); l = [x for x in ver().splitlines() if re.search(r'Photo taken|Media item|Foto tirada', x)]
    if l: x1, y1, x2, y2 = map(int, re.findall(r'\d+', l[0])[:4]); adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)); time.sleep(1.5); [tocar(b, 2) for b in ('Add', 'Done') if tem(b)][:1]
    n = len(hermes()); ok('a foto entra na barra', espera('Remover', 15)); foto('05-na-barra'); ate(lambda: not tem('Enviando'), 15); tocar('Fale com a Rami'); escrever('olha a foto'); tocar('Enviar mensagem'); a = ate(lambda: [r for r in hermes()[n:] if '[[arquivo:' in r['input']], 15); ok('chega ao Hermes', a); fechar_teclado(); adb('shell', 'rm -f /sdcard/Pictures/prova-grande.jpg')
    t = adb('shell', 'su', '0', 'ls', '-l', f'/data/data/{PACOTE}/cache/conversas'); g = [int(x.split()[4]) for x in t.splitlines() if x.endswith('.jpg')]; ok('diminuída antes de subir', g and max(g) < os.path.getsize(p), (g, os.path.getsize(p)))
@bloco
def camera():
    antes = adb('shell', 'content query --uri content://media/external/images/media --projection _id').count('Row'); adb('shell', 'pm grant com.android.camera2 android.permission.CAMERA; pm grant com.android.camera2 android.permission.ACCESS_FINE_LOCATION'); tocar('Anexar'); tocar('Tirar foto'); ok('abre a câmera', ate(lambda: 'camera' in foco().lower(), 15), foco()); time.sleep(4); foto('06-camera'); [tocar(b, 1) for b in ('NEXT', 'Next', 'Got it') if tem(b)]
    adb('shell', 'input', 'keyevent', '27'); time.sleep(4); foto('07-tirada'); tocar('Done', 10); ok('a foto entra na barra', espera('Remover', 15)); foto('08-na-barra'); ok('e não sobra cópia na galeria', ate(lambda: adb('shell', 'content query --uri content://media/external/images/media --projection _id').count('Row') == antes, 8)); tocar('Remover')
@bloco
def som():
    adb('shell', 'pm', 'grant', PACOTE, 'android.permission.RECORD_AUDIO'); tocar('Gravar áudio'); espera('Cancelar', 8); time.sleep(4); tocar('Concluir'); ok('gravou', espera('Mensagem de voz', 10)); m = re.search(r'\) (\d):(\d\d)\n', ver()); ok('com a duração certa', m and 3 <= int(m[2]) <= 9, m and m[0]); tocar('Ouvir áudio'); time.sleep(1); t = adb('shell', 'dumpsys', 'audio'); u = re.search(r'userId=(\d+)', adb('shell', 'dumpsys', 'package', PACOTE)) or re.search(r'uid=(\d+)', adb('shell', 'dumpsys', 'package', PACOTE))
    ok('toca', u and re.search(rf'u/pid:{u[1]}/\d+.*state:started', t), u and u[1]); foto('09-tocando'); tocar('Remover mensagem de voz'); ok('e sai da barra', ate(lambda: not tem('Mensagem de voz'), 6))
    tocar('Ouvir resposta'); ok('lê a resposta em voz alta, ou diz por que não', ate(lambda: tem('Parar leitura') or tem('voz'), 10)); foto('10-lendo'); emu('tocar', 'Parar leitura', quieto=True)
@bloco
def restaurar():
    c = {k: v for k, v in docs()['docs'].items()}; c['tasks'] = {'items': [{'id': 'rest1', 'title': 'Veio da cópia', 'done': False, 'prio': 2, 'due': ''}]}; p = FOTOS + '/copia.json'; json.dump(c, open(p, 'w')); adb('push', p, SALVOS + '/copia-prova.json')
    ir('AJUSTES|'); [emu('rolar', 'baixo') for _ in range(2)]; tocar('Restaurar uma cópia'); ok('abre os arquivos', ate(lambda: 'documentsui' in foco(), 12), foco()); espera('copia-prova', 8) or (tocar('Show roots'), tocar('Downloads')); tocar('copia-prova.json'); time.sleep(2); foto('11-restaurar'); ok('pergunta antes', tem('Restaurar') and [t for t in itens('tasks') if t['id'] != 'rest1']); emu('tocar', 'Restaurar'); ok('os dados voltam', ate(lambda: [t['title'] for t in itens('tasks')] == ['Veio da cópia'], 15), itens('tasks')[:2]); adb('shell', f'rm -f {SALVOS}/copia-prova.json')
fim()
