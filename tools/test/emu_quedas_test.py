"""A prova do celular conta queda do nosso app, e só dela."""
import os, sys, unittest
sys.dont_write_bytecode = True; sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../ferramentas'))
from emu import quedas_nossas
def queda(pid, dono): return [f'E/AndroidRuntime({pid:>5}): FATAL EXCEPTION: main'] + ([f'E/AndroidRuntime({pid:>5}): Process: {dono}, PID: {pid}'] if dono else []) + [f'E/AndroidRuntime({pid:>5}): java.lang.IllegalStateException']
class Quedas(unittest.TestCase):
    def test_a_nossa_fica(self):
        for nome in ('app.minhavida.teste', 'app.minhavida', 'app.minhavida.teste:servico'): self.assertEqual(quedas_nossas(queda(900, nome)), queda(900, nome))
    def test_a_do_google_sai(self): self.assertEqual(quedas_nossas(queda(1521, 'com.google.android.gms')), [])
    def test_sem_dono_escrito_fica(self): self.assertEqual(quedas_nossas(queda(77, '')), queda(77, ''))
    def test_as_duas_juntas(self): self.assertEqual(quedas_nossas(queda(1521, 'com.google.android.gms') + queda(900, 'app.minhavida.teste')), queda(900, 'app.minhavida.teste'))
    def test_erro_que_o_app_registrou_fica(self): self.assertEqual(quedas_nossas(['E/Armazem (  900): não gravou notes']), ['E/Armazem (  900): não gravou notes'])
unittest.main()
