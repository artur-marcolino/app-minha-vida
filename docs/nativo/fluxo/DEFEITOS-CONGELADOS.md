# Os 12 defeitos da Parte 1, congelados

Escritos por um agente que não podia ver testes, roteiros nem o plano, contra `af88fff`, antes de os roteiros e as fotos existirem (patches de 23/12, 17:54). 3 de regra (r), 3 visuais (v), 3 de Android (a), 3 de Windows (w). O texto e os patches ficam só no ramo local `fluxo-defeitos-local` (commit `d833e8fdd5`), porque este repositório é público e código com defeito não entra nele. O que congela a lista são estes resumos sha256:

```
0ecfa968fd0feb6aaa609c67015e8c05444f1220df6179095c1a0e31a158215a  LISTA.md
b6b9ff431be7ac48facc631bdc629b3bf105e17d1f6a332aa4f4dcb0f0948eaa  a1.patch
110dc7f1720a6ea1d917e29ece6e247e4c93ef4a4253778dcc7e60e469045282  a2.patch
0521108ae52cd15b2867b7cb9998c9bc5f7a278d5fcaecc61081e81e697c51d3  a3.patch
467bcbf2054ad8805485367682d0a1c21168fc93e4f36f20433aa63f56bf3e55  r1.patch
44f82df630c3bd09f49be08b93e6917d79666db52cdc338dcf6ede2f0d937606  r2.patch
bbcd323fa58ba3f94bdf3e49f1b3ac7be05c1ddca1d240d17fe98a6725b709df  r3.patch
f2c10e13c50328ccf3710739b8a7a1bcce22e3302b68021103bcecaf9f911f32  v1.patch
55ae265034301c93e5543fb187df44c746e0b69e1442f0f28b55736ed5e01ebb  v2.patch
d4f1131d7817414c6af2a5835f3fc8c4b41f8aa9245a4b0dd7289784e89019cd  v3.patch
d83b9d4339ed36d4d22838446ea38ebfef8266f538535c5406c0a4a4b07db364  w1.patch
f98040a7b565ff1f44dc53f953606ff7dc0c651c8d1f1eadc3f4d4f56c625471  w2.patch
02bd790f9f6b11638c9b8c1888ad9645b94360d419673c258da7fe7bc44c57b6  w3.patch
```

Os testes não foram escritos nem mudados com base na lista: quem fez a bancada só viu os nomes dos arquivos até este commit.

## Segunda rodada

A primeira não cumpriu o critério: pegou 3 de 3 de regra e 3 de 3 visuais, sem alarme falso, mas 0 de 3 de Android na passada curta, e a atualização do Windows só na completa. A causa geral foi corrigida em `fd589f2`, e **os testes ficaram fechados nesse commit**. Só depois um autor novo, com as mesmas proibições, escreveu 12 defeitos diferentes (ramo local `fluxo-defeitos-local`, commit `52429a961a`). A saída dele mostrou a lista a quem conduz o teste antes deste congelamento; por isso o que vale como prova é a data de `fd589f2`: nada em testes ou roteiros muda depois dele até o fim da rodada.

```
81875c7815510bb0252c6e85d4e26842c751ddc0bfb66dee6ab8ed2f162873b3  LISTA.md
9a9c428c4132312684b13c747c6e05392e925ff3c35b406fdc6c0dc52439c642  a1.patch
f6f2257b0b73b4e8e62861f43809140550b472abd7c186593e5c7c4b17010dff  a2.patch
f743e2112099e7214a16acab70f641bf642bf9c49232621498337df1c483ada7  a3.patch
2c27f09bde7b8abbb7ff771b0651ea20ff3b6fdd00ce338177c81bb1fa6762d4  r1.patch
6d48d5596697d0a804e401f7509fcbb172268c28ea740ef00fc72580e2733fd6  r2.patch
236ca053abdd8314f5185c402ef0d9c9b40c015d72c25c109af12599c76f3b98  r3.patch
fbd6ade12150d0414c4da8a2b0c69bc747ae9f16f0b01c38f47988447e57638b  v1.patch
6515629c9ba4063d1988cfb76ca250c5e3d384fb867fc232d02475540f8bdb5a  v2.patch
8d5f40d958f93c737ee68fa8b3a899669dc73a9fce466a81fa75527c4ca13774  v3.patch
1c495dfd128933d2bbb72a095983b8cdfaf7e4060c46f14db358d50ee1379e12  w1.patch
236fc58864a59951e313b68e47b8da53c1c770492ab8676b480d8035f6332c84  w2.patch
f485e298551ab3ce1b3904d0015f9004bd317d06e61fb7d0beac3f595f445243  w3.patch
```
