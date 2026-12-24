// `npm run deploy` foi desligado de propósito e só mostra este aviso.
// Ele punha o servidor antigo (Worker) de volta no endereço público, e o app passava a gravar no banco congelado (D1),
// enquanto os dados de verdade estão no notebook. Não troque isto pelo comando antigo: tools/test/deploy-bloqueado.test.mjs confere.
console.error(`
npm run deploy está DESLIGADO. Nada foi publicado.

Este comando poria o servidor antigo no ar, gravando no banco congelado.
Desde 23/12/2026 o servidor, o banco e os arquivos ficam no notebook.

Como publicar hoje (só com o OK do dono), no código do ramo nativo:
  servidor e versão web ... servidor/instalar.sh
  aplicativos ............. ferramentas/publicar-app.sh
Guia: docs/nativo/OPERACAO.md
`);
process.exit(1);
