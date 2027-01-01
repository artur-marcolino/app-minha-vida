"""Digitar e achar no celular simulado: a palavra que o corretor trocou volta a ser a digitada, e o dia 1 não é o dia 11."""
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
class Achar(unittest.TestCase):
    def acha(self, t, *ds): return (emu.achar(t, [dict(t='', d=d, toque=True) for d in ds]) or {}).get('d')
    def test_dia_1_nao_e_dia_11(self): self.assertEqual(self.acha('Sexta, 1', 'Sexta, 11, com algo marcado', 'Sexta, 18', 'Sexta, 1, com algo marcado'), 'Sexta, 1, com algo marcado')
    def test_o_inteiro_ganha_e_o_pedaco_ainda_serve(self): self.assertEqual(self.acha('Sexta, 1', 'Sexta, 1, hoje', 'Sexta, 1'), 'Sexta, 1'); self.assertEqual(self.acha('desenho', 'Aula de desenho, das 19:00'), 'Aula de desenho, das 19:00')
unittest.main()
