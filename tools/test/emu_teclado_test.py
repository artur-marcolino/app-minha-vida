"""O corretor do teclado do Android troca palavra sozinho: a prova percebe e põe de volta."""
import os, sys, unittest
from unittest import mock
sys.dont_write_bytecode = True; sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../ferramentas'))
import emu
class Corretor(unittest.TestCase):
    def test_palavra_trocada(self): self.assertEqual(emu.trocado('comprar pilha', ['Compared pilha']), 'Compared pilha')
    def test_igual_ou_so_maiuscula(self):
        for c in ('comprar pilha', 'Comprar pilha', 'Comprar pilha '): self.assertIsNone(emu.trocado('comprar pilha', [c]))
    def test_outro_campo_nao_e_troca(self):
        for c in ('', 'Marcar na quinta, 31', 'já havia texto e comprar pilha'): self.assertIsNone(emu.trocado('comprar pilha', [c]))
    def digita(self, campo):
        feito = []
        with mock.patch.multiple(emu, adb=lambda *a, **k: '36' if 'getprop' in a else 'mInputShown=true', leitor_diz=lambda l: 'ok', tela=lambda *a: [{'campo': True, 't': campo}], teclas=lambda *c: feito.append(('teclas', len(c))), colar=lambda t: feito.append(('colar', t))): emu.main(['escrever', 'comprar pilha'])
        return feito
    def test_apaga_e_cola(self): self.assertEqual(self.digita('Compared pilha'), [('teclas', 22), ('colar', 'comprar pilha')])
    def test_certo_nao_mexe(self): self.assertEqual(self.digita('Comprar pilha'), [])
unittest.main()
