# App de computador no Windows

O mesmo programa do Ubuntu (`android/desktop`), num instalador `.msi` gerado pelo GitHub. Windows 10 (1809 ou mais novo) ou 11, de 64 bits.

## Instalar

1. Abra o `MinhaVida-<versão>.msi`.
2. O instalador não é assinado (o certificado é pago), então o Windows pode mostrar a tela azul "O Windows protegeu o computador": **Mais informações**, **Executar assim mesmo**. O navegador também pode avisar no download: **Manter**.
3. Não pede senha de administrador. A janela de progresso some sozinha no fim; o Minha Vida fica no menu Iniciar e na área de trabalho.
4. Abra, toque em **Entrar com o Google** e escolha a conta dona do app. O navegador abre, e a janela entra sozinha.

Conferir o arquivo, se quiser: no PowerShell, `Get-FileHash .\MinhaVida-<versão>.msi` tem de dar o sha256 que veio com ele.

**Tirar:** Configurações, Aplicativos, Minha Vida, Desinstalar. Os dados guardados no PC ficam; para apagá-los, saia da conta no app antes de desinstalar.

## Onde fica cada coisa

| O quê | Onde |
|---|---|
| Programa | `%LOCALAPPDATA%\Minha Vida` |
| Dados deste PC | `%LOCALAPPDATA%\Minha Vida Dados\dados` |
| Cópias de imagens e o registro de erros (`registro.txt`) | `%LOCALAPPDATA%\Minha Vida Dados\cache` |
| Arquivos abertos ou compartilhados da conversa | `Downloads\Minha Vida` |

## O que muda em relação ao Linux

O que depende do sistema passa por `app/minhavida/pc/Sistema.kt`; o que só existe no Windows está em `pc/Windows.kt` e em `resources/windows/*.ps1`.

| Função | No Windows |
|---|---|
| Sessão | cifrada pelo Windows (DPAPI): copiada para outro PC ou usuário, não abre |
| Login | navegador padrão, com volta por `127.0.0.1`. Portas de 65000 para cima são recusadas pelo servidor, e o app sorteia outra |
| Certificados | os do Java mais os do Windows, para funcionar com antivírus e redes de empresa que examinam o HTTPS |
| Avisos | os do próprio Windows (toast), com o app aberto ou minimizado: o texto da Rami e, no pedido de aprovação, Aprovar e Recusar. O que não foi visto fica na central. O botão abre um endereço `app.minhavida.pc:` registrado só para o usuário, e só vale com o segredo sorteado para aquele aviso |
| Som do celular e do navegador | decodificadores do Windows, pelo PowerShell que vem com ele |
| Ler em voz alta | voz em português do Windows. Se faltar: Configurações, Hora e idioma, Fala, Adicionar vozes |
| Microfone | Configurações, Privacidade, Microfone, "permitir que aplicativos da área de trabalho acessem" |
| Abrir arquivo da conversa | programa padrão. Executáveis e scripts não abrem: o app mostra a pasta |

## Gerar uma versão

1. Suba `versao` e `codigo` em `android/desktop/build.gradle.kts` (a versão tem de crescer, ou o Windows não troca o programa).
2. Envie o ramo. O fluxo `computador` (`.github/workflows/windows.yml`) testa, gera o `.msi`, instala, abre, entra num servidor de demonstração, usa, atualiza e desinstala (`ferramentas/prova-windows.ps1`). Veja as fotos do artefato `fotos`.
3. Baixe: `gh api --allow-escape-sequences repos/artur-marcolino/app-minha-vida/actions/artifacts/<id>/zip > MinhaVida-<versão>.msi` (o `gh run download` só aceita zip; o id está em `gh api repos/artur-marcolino/app-minha-vida/actions/runs/<número>/artifacts`) e confira o sha256 com o do resumo da execução. O artefato some em 90 dias, e baixar pelo navegador pede login no GitHub (qualquer conta).
4. Para o programa instalado se atualizar por Ajustes: `ferramentas/publicar-windows.sh <arquivo.msi> <codigo> <nome>`, com o servidor já numa versão que tenha `/api/app/instalador`. A rota está no ar desde 23/12/2026. A prova baixa o 1.3.0 entregue ao dono, confere o sha256 e o atualiza pelo botão, conferindo login e dados.

O artefato é público, como o repositório: o fluxo falha se entrar chave, `.env` ou a arte da Eldreda. A arte do ZZZ vai junto, porque já está no repositório por decisão do dono.

## Dois modos de prova

`ferramentas/enviar.sh rapido` a cada mudança no app; o completo roda sozinho de madrugada (`madrugada.sh`); `ferramentas/enviar.sh esperar` traz o resultado e o passo que falhou. Nenhum dos dois publica nada.

| | Rápido (`windows-rapido.yml`) | Completo (`windows.yml`) |
|---|---|---|
| Ramo no GitHub | `rapido/<ramo>` | `completo/<ramo>`, `nativo`, `nativo-windows`, `nativo-avisos` |
| Faz | testes, um instalador, instalar, abrir, entrar, gravar uma tarefa e os roteiros de `ferramentas/roteiros/ATUAL` | tudo: usuário comum, todos os roteiros, atualizar a partir do 1.3.0, desinstalar, Linux e Android |
| Envio novo | não cancela o anterior | cancela o anterior do mesmo ramo |
| Segredo e arte proibida | `ferramentas/confere-instalador.sh` | o mesmo |

- A completa monta o instalador uma vez e anda em três frentes ao mesmo tempo: os testes, `-Parte usar` e `-Parte atualizar` (`prova-windows.ps1`). Falhou uma? `gh run rerun <número> --failed` repete só ela, com o mesmo instalador.
- `enviar.sh` só envia com o `bancada.sh rapido` verde naquele commit, sem mudança fora dele, e mostra e revisa antes o que vai para o repositório público.
- Roteiro da função: `ferramentas/roteiros/<função>.ps1`, com o nome em `ATUAL`. Ele roda com o app aberto e dentro da conta, e usa as peças de `prova-windows.ps1`. O completo roda todos.

## Primeira versão (23/12/2026)

`MinhaVida-1.3.0.msi`, 77.619.936 bytes, sha256 `8db33deddd2aba7d067863d77ac700bda14411260e92b31211824c17564162af`, do commit `3211ebb`, execução [51396137137](https://github.com/artur-marcolino/app-minha-vida/actions/runs/51396137137). Suposição: o outro PC do dono é Windows de 64 bits; ele aprovou o plano, mas não disse o sistema.
