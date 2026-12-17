// Estela · ponto de entrada. O tema aplica cedo; a ponte (api.js) carrega primeiro; depois cada parte do app roda
// ao abrir, na mesma ordem do antigo arquivo único.
import './demo.js'; // versão de demonstração: troca o servidor por respostas no próprio navegador (precisa vir primeiro)
import './app/estela-tema.js';
import { conta } from './api.js';
import { __init_base } from './app/base.js';
import { __init_identidade, ui } from './app/identidade.js';
import { __init_google } from './app/google.js';
import { __init_banco } from './app/banco.js';
import { __init_investimentos } from './app/investimentos.js';
import { __init_exemplo } from './app/exemplo.js';
import { __init_armazenamento, flushSaves } from './app/armazenamento.js';
import { __init_ajudantes } from './app/ajudantes.js';
import { __init_telas } from './app/telas.js';
import { __init_habitos } from './app/habitos.js';
import { __init_estudos_fsrs } from './app/estudos-fsrs.js';
import { __init_estudos_historico, wNow } from './app/estudos-historico.js';
import { __init_estudos_fila } from './app/estudos-fila.js';
import { __init_estudos_pagina } from './app/estudos-pagina.js';
import { __init_estudos_estatisticas } from './app/estudos-estatisticas.js';
import { __init_estudos_baralho, openCardForm, openDeck, sInfo } from './app/estudos-baralho.js';
import { __init_estudos_sessao, sOpen } from './app/estudos-sessao.js';
import { __init_estudos_importar } from './app/estudos-importar.js';
import { __init_zzz, render } from './app/zzz.js';
import { __init_hermes } from './app/hermes.js';
import { __init_dialogos, closeLayer, prefsDlg, remove, toast } from './app/dialogos.js';
import { __init_comandos } from './app/comandos.js';
import { __init_eventos } from './app/eventos.js';
import { __init_gestos } from './app/gestos.js';
import { __init_inicio } from './app/inicio.js';

// Nos testes locais (tools/dev), algumas funções ficam à mão no console da página. No ar, nada é exposto.
if (/^(127\.0\.0\.1|localhost)$/.test(location.hostname)) Object.assign(window, { closeLayer, conta, remove, flushSaves, openCardForm, openDeck, prefsDlg, render, sInfo, sOpen, toast, wNow, ui });

__init_base();
__init_identidade();
__init_google();
__init_banco();
__init_investimentos();
__init_exemplo();
__init_armazenamento();
__init_ajudantes();
__init_telas();
__init_habitos();
__init_estudos_fsrs();
__init_estudos_historico();
__init_estudos_fila();
__init_estudos_pagina();
__init_estudos_estatisticas();
__init_estudos_baralho();
__init_estudos_sessao();
__init_estudos_importar();
__init_zzz();
__init_hermes();
__init_dialogos();
__init_comandos();
__init_eventos();
__init_gestos();
__init_inicio();
