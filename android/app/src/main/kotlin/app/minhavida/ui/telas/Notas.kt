package app.minhavida.ui.telas

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject

/** arg: "" a lista, "nota:<id>" uma nota, "novo" começa uma (vira "nova:<id>:<grupo>", que só é gravada quando tiver algo escrito). */
@Composable fun TelaNotas(arg: String) {
    val nav = LocalNav.current
    when {
        arg == "novo" -> LaunchedEffect(Unit) { nav.trocar(Area.NOTAS, "nova:${novoId()}:") }
        arg.startsWith("nova:") -> arg.removePrefix("nova:").let { NotaAberta(it.substringBefore(':'), true, it.substringAfter(':', "")) }
        arg.startsWith("nota:") -> NotaAberta(arg.removePrefix("nota:"), false, "")
        else -> ListaNotas()
    }
}

private const val TODAS = "all"; private const val SEM_GRUPO = "none"

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ListaNotas() {
    val mv = LocalMv.current; val nav = LocalNav.current; val hoje = hojeAgora()
    val documento = doc("notes"); val todas = itens("notes"); val grupos = remember(documento) { gruposDeNotas(documento) }
    var busca by rememberSaveable { mutableStateOf("") }
    // o grupo aberto fica guardado neste aparelho, como no app web
    var filtro by rememberSaveable { mutableStateOf(mv.prefs.getString("notas.grupo", TODAS) ?: TODAS) }
    fun filtrar(g: String) { filtro = g; mv.prefs.edit().putString("notas.grupo", g).apply() }
    var opcoes by rememberSaveable { mutableStateOf<String?>(null) }
    var folhaGrupo by rememberSaveable { mutableStateOf<String?>(null) }
    val haSem = remember(todas, grupos) { grupos.isNotEmpty() && todas.any { grupoDe(it, grupos) == null } }
    val aberto = grupos.find { it.id == filtro }; val f = if (aberto != null || (filtro == SEM_GRUPO && haSem)) filtro else TODAS

    val textos = remember(todas) { lazy(LazyThreadSafetyMode.NONE) { todas.associate { it.id to norm(it.txt("title") + " " + it.txt("body")) } } }
    val l = remember(todas, grupos, f, busca) {
        val q = norm(busca.trim())
        ordenarNotas(todas.filter { n -> (f == TODAS || if (f == SEM_GRUPO) grupoDe(n, grupos) == null else n.txt("grp") == f) && (q.isEmpty() || q in textos.value.getValue(n.id)) })
    }
    val secoes = remember(l, hoje) { l.groupBy { secaoDaNota(it, hoje) }.toSortedMap() }
    fun nova() = nav.ir(Area.NOTAS, "nova:${novoId()}:${aberto?.id ?: ""}")

    Tela(Area.NOTAS, aoCriar = ::nova, criarDescricao = "Nova nota") {
        item {
            Janela("NOTAS.DIR") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Campo(busca, { busca = it }, Modifier.weight(1f), dica = "Buscar nas notas", teclado = KeyboardOptions(imeAction = ImeAction.Search))
                    if (busca.isNotEmpty()) BotaoIcone(Icone.x, "Limpar busca", { busca = "" })
                }
                FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(6.dp)) {
                    FichaGrupo("Todas", null, f == TODAS) { filtrar(TODAS) }
                    for (g in grupos) FichaGrupo(g.txt("name"), g.txt("color"), f == g.id) { filtrar(g.id) }
                    if (haSem) FichaGrupo("Sem grupo", null, f == SEM_GRUPO) { filtrar(SEM_GRUPO) }
                    Botao("Grupo", { folhaGrupo = "" }, icone = Icone.plus, descricao = "Novo grupo", altura = 34.dp)
                }
                if (aberto != null) Row(Modifier.fillMaxWidth().background(Cor.lilasClaro).padding(start = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Ponto(aberto.txt("color")); T(aberto.txt("name"), Modifier.weight(1f), Letra.barra, linhas = 1); T("Editar grupo", Modifier.clickable(role = Role.Button) { folhaGrupo = aberto.id }.padding(horizontal = 10.dp, vertical = 15.dp), Letra.rotulo, Cor.azul, 1)
                }
                if (l.isEmpty()) {
                    if (busca.isNotBlank()) Vazio("Nenhuma nota encontrada", "Tente outro termo ou limpe a busca.", "Limpar busca", Icone.x) { busca = "" }
                    else if (aberto != null) Vazio("Nenhuma nota em ${aberto.txt("name")}", "Comece uma já neste grupo.", "Nova nota", aoTocar = ::nova)
                    else Vazio("Um lugar calmo para suas ideias", "Lembretes, listas e rascunhos ficam aqui.", "Nova nota", aoTocar = ::nova)
                }
                for ((s, ns) in secoes) Column {
                    Secao(s.nome)
                    ns.forEachIndexed { i, n -> key(n.id) {
                        val g = grupoDe(n, grupos)
                        Linha(onClick = { nav.ir(Area.NOTAS, "nota:${n.id}") }, aoSegurar = { opcoes = n.id }, ultima = i == ns.lastIndex) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(n.txt("title").ifBlank { "Sem título" }, Modifier.weight(1f), Letra.barra, linhas = 1); T(dataDaNota(n.longo("updated"), s, hoje), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
                                Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(remember(n) { previaDaNota(n.txt("body")) }.ifEmpty { "Sem texto" }, Modifier.weight(1f), Letra.miudo, Cor.apagado, 1); if (g != null) Ponto(g.txt("color"), "Grupo ${g.txt("name")}") }
                            }
                        }
                    } }
                }
            }
        }
    }
    opcoes?.let { id -> val n = todas.find { it.id == id }; if (n != null) FolhaNota(n, grupos, { opcoes = null }) { mv.apagar("notes", id, "Nota apagada") } else LaunchedEffect(id) { opcoes = null } }
    folhaGrupo?.let { id -> FolhaGrupo(grupos.find { it.id == id }, grupos, { folhaGrupo = null }) { filtrar(it ?: TODAS) } }
}

@Composable internal fun Ponto(cor: String, descricao: String? = null) = Box(Modifier.size(12.dp).background(corDe(cor)).border(1.dp, Color.Black).then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier))
@Composable private fun FichaGrupo(nome: String, cor: String?, ligada: Boolean, aoTocar: () -> Unit) =
    Box(Modifier.heightIn(min = 48.dp).selectable(ligada, role = Role.RadioButton, onClick = aoTocar), Alignment.Center) {
        Row(Modifier.background(if (ligada) Cor.azul else Cor.janela).relevo(ligada).heightIn(min = 34.dp).padding(horizontal = 11.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (cor != null) Ponto(cor); T(nome, Modifier.widthIn(max = 200.dp), Letra.rotulo, if (ligada) Color.White else Cor.texto, 1) }
    }

internal fun fixarNota(mv: app.minhavida.dados.Mv, n: JsonObject) { val v = !n.sim("pinned"); mv.editar("notes", n.id) { it.com("pinned" to v) }; mv.avisar(if (v) "Fixada no topo" else "Nota desafixada") }

/** Tudo o que dá para fazer com uma nota: fixar, mudar de grupo, copiar, compartilhar e apagar. */
@Composable internal fun FolhaNota(n: JsonObject, grupos: List<JsonObject>, fechar: () -> Unit, apagar: () -> Unit) {
    val mv = LocalMv.current; val c = androidx.compose.ui.platform.LocalContext.current; val g = grupoDe(n, grupos)
    var etapa by rememberSaveable { mutableStateOf("") }
    val titulo = n.txt("title"); val corpo = n.txt("body")
    fun mover(id: String?, nome: String?) { mv.editar("notes", n.id) { it.com("grp" to id) }; mv.avisar(if (nome != null) "Movida para $nome" else "Nota sem grupo"); fechar() }
    when (etapa) {
        "" -> Folha("OPCOES.DLG", fechar) {
            T(titulo.ifBlank { "Sem título" }, estilo = Letra.barra, linhas = 2)
            Column {
                ItemMenu(if (n.sim("pinned")) "Desafixar" else "Fixar no topo", Icone.pin, { fixarNota(mv, n); fechar() })
                ItemMenu("Mudar de grupo", Icone.menu, { etapa = "mover" }, g?.txt("name") ?: "Sem grupo")
                ItemMenu("Copiar texto", Icone.note, { c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("nota", listOf(titulo, corpo).filter { it.isNotEmpty() }.joinToString("\n\n"))); mv.avisar("Nota copiada"); fechar() })
                ItemMenu("Compartilhar", Icone.exit, {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, titulo.ifBlank { "Nota" }).putExtra(android.content.Intent.EXTRA_TEXT, corpo.ifBlank { titulo })
                    c.startActivity(android.content.Intent.createChooser(i, titulo.ifBlank { "Nota" })); fechar()
                })
                ItemMenu("Apagar nota", Icone.trash, { fechar(); apagar() })
            }
        }
        "mover" -> Folha("MUDAR-DE-GRUPO.DLG", fechar) {
            Column(Modifier.selectableGroup()) {
                LinhaGrupo("Sem grupo", null, g == null) { mover(null, null) }
                for (x in grupos) LinhaGrupo(x.txt("name"), x.txt("color"), x.id == g?.id) { mover(x.id, x.txt("name")) }
            }
            Botao("Novo grupo", { etapa = "grupo" }, icone = Icone.plus)
        }
        else -> FolhaGrupo(null, grupos, fechar, nota = n.id) {}
    }
}
@Composable private fun LinhaGrupo(nome: String, cor: String?, ligada: Boolean, aoTocar: () -> Unit) =
    Row(Modifier.fillMaxWidth().pontosEmbaixo().selectable(ligada, role = Role.RadioButton, onClick = aoTocar).heightIn(min = 48.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (cor != null) Ponto(cor) else Box(Modifier.size(12.dp).background(Cor.campo).border(1.dp, Color.Black)); T(nome, Modifier.weight(1f), linhas = 1); if (ligada) Pixel(Icone.check, 16.dp, Cor.azul)
    }

/** Criar (g = null) ou editar um grupo. nota = a nota que vai para o grupo novo. aoTerminar recebe o grupo que deve ficar aberto, ou null se foi apagado. */
@Composable internal fun FolhaGrupo(g: JsonObject?, grupos: List<JsonObject>, fechar: () -> Unit, nota: String? = null, aoTerminar: (String?) -> Unit) {
    val mv = LocalMv.current; val nome0 = g?.txt("name") ?: ""; val cor0 = remember { g?.txt("color")?.takeIf { c -> CORES_ITEM.any { it.first == c } } ?: if (g != null) "lav" else CORES_ITEM[grupos.size % 6].first }
    var nome by rememberSaveable { mutableStateOf(nome0) }; var cor by rememberSaveable { mutableStateOf(cor0) }
    val limpo = nomeDeGrupo(nome); val repetido = limpo.isNotEmpty() && grupos.any { it.id != g?.id && norm(it.txt("name")) == norm(limpo) }
    fun gruposDoDoc(d: JsonObject) = d["groups"].lista().orEmpty().filterIsInstance<JsonObject>()
    fun salvar() {
        if (limpo.isEmpty() || repetido) return
        val id = g?.id ?: novoId()
        mv.mudarDoc("notes") { d ->
            val gs = gruposDoDoc(d)
            val novo = d.com("groups" to if (g != null && gs.any { it.id == id }) gs.map { if (it.id == id) it.com(*listOfNotNull(("name" to limpo).takeIf { limpo != nome0 }, ("color" to cor).takeIf { cor != cor0 }).toTypedArray()) else it } else gs + objeto("id" to id, "name" to limpo, "color" to cor))
            if (nota == null) novo else novo.com("items" to novo["items"].lista().orEmpty().map { n -> n.obj()?.takeIf { it.id == nota }?.com("grp" to id) ?: n })
        }
        mv.avisar(if (g != null) "Grupo salvo" else if (nota != null) "Nota movida para $limpo" else "Grupo $limpo criado"); aoTerminar(id); fechar()
    }
    fun apagar() {
        val x = g ?: return; var eram = emptySet<String>()
        mv.mudarDoc("notes") { d -> eram = d["items"].lista().orEmpty().mapNotNull { it.obj() }.filter { it.txt("grp") == x.id }.map { it.id }.toSet(); apagarGrupo(d, x.id) }
        aoTerminar(null); fechar()
        mv.avisar("Grupo ${x.txt("name")} apagado" + if (eram.isEmpty()) "" else "; as notas ficaram", "Desfazer") { mv.mudarDoc("notes") { devolverGrupo(it, x, eram) }; aoTerminar(x.id) }
    }
    Folha(if (g == null) "NOVO-GRUPO.DLG" else "GRUPO.DLG", fechar, nome != nome0 || cor != cor0, botoes = {
        if (g != null) Botao("Apagar grupo", ::apagar, icone = Icone.trash)
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = limpo.isNotEmpty() && !repetido)
    }) {
        Campo(nome, { nome = it.take(40) }, rotulo = "Nome", dica = "Faculdade, Pessoal, Ideias", erro = if (repetido) "Já existe um grupo com esse nome." else null)
        SeletorCor(cor) { cor = it }
    }
}
