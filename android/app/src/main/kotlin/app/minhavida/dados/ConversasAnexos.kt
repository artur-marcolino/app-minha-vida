package app.minhavida.dados

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.edit
import app.minhavida.nucleo.*
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonArray
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.net.URLEncoder

const val MAX_ANEXOS = 10
private const val MAX_BYTES = 20L * 1024 * 1024

/** Um anexo na barra de escrita. O arquivo fica guardado no aparelho até a mensagem sair, para não se perder ao fechar o app. */
data class Anexo(
    val local: String, val nome: String, val tipo: String, val tamanho: Long, val arquivo: File, val estado: Estado = Estado.PARADO, val progresso: Float = 0f, val erro: String = "",
    val meta: ArquivoConversa? = null, val voz: Boolean = false, val dur: Long = 0,
) {
    /** PARADO = ainda não subiu (conversa nova sobe só ao enviar). */
    enum class Estado { PARADO, ENVIANDO, PRONTO, ERRO }
    val id get() = meta?.id
}

/** Anexos que saem e arquivos que chegam. */
class Anexador(private val cs: Conversas) {
    private val app = cs.app; private val prefs get() = cs.mv.prefs
    private val pasta = File(app.filesDir, "anexos").apply { mkdirs() }
    private val baixados = File(app.cacheDir, "conversas").apply { mkdirs() }
    private val envios = HashMap<String, Job>()
    /** Imagens das conversas: mesma sessão do app e cópia em disco, para abrir sem internet. */
    val imagens by lazy { ImageLoader.Builder(app).components { add(OkHttpNetworkFetcherFactory(callFactory = { cs.mv.http.cliente })) }.build() }
    fun endereco(id: String) = cs.mv.http.url("/api/hermes/arquivos/$id")

    /* ---------- o que está na barra ---------- */
    fun guardar(c: ConversaAberta) = prefs.edit {
        if (c.anexos.isEmpty()) remove("conversa.anexos.${c.id}") else putString("conversa.anexos.${c.id}", JsonArray(c.anexos.map { a ->
            objeto("local" to a.local, "nome" to a.nome, "tipo" to a.tipo, "tamanho" to a.tamanho, "arquivo" to a.arquivo.name, "voz" to a.voz, "dur" to a.dur,
                "meta" to a.meta?.let { m -> objeto("id" to m.id, "nome" to m.nome, "tipo" to m.tipo, "tamanho" to m.tamanho, "origem" to "dono", "criado" to m.criado) })
        }).toString())
    }
    fun guardados(id: String): List<Anexo> = prefs.getString("conversa.anexos.$id", null)?.let { t -> runCatching { lerJson(t).lista() }.getOrNull() }.orEmpty().mapNotNull { it.obj() }.mapNotNull { o ->
        val meta = o["meta"].obj()?.let(::arquivoDe); val f = File(pasta, o.txt("arquivo"))
        if (meta == null && !f.exists()) null else Anexo(o.txt("local"), o.txt("nome"), o.txt("tipo"), o.longo("tamanho"), f, if (meta != null) Anexo.Estado.PRONTO else Anexo.Estado.PARADO, meta = meta, voz = o.sim("voz"), dur = o.longo("dur"))
    }
    fun esquecer(id: String) { guardados(id).forEach { it.arquivo.delete() }; prefs.edit { remove("conversa.anexos.$id") } }
    fun limpar() { envios.values.forEach { it.cancel() }; envios.clear(); pasta.listFiles()?.forEach { it.delete() }; baixados.listFiles()?.forEach { it.delete() }; imagens.diskCache?.clear(); imagens.memoryCache?.clear() }

    fun novoArquivo(ext: String) = File(pasta, novoId() + "." + ext)
    private fun mudar(c: ConversaAberta, local: String, f: (Anexo) -> Anexo) { c.anexos = c.anexos.map { if (it.local == local) f(it) else it } }

    /** Fotos, vídeos e arquivos escolhidos: copia para o app (a permissão de leitura do Android é temporária) e começa a subir. */
    suspend fun juntar(c: ConversaAberta, uris: List<Uri>) {
        val vagas = MAX_ANEXOS - c.anexos.size
        if (uris.size > vagas) c.recado = Recado("Máximo de $MAX_ANEXOS anexos por mensagem.")
        for (u in uris.take(maxOf(0, vagas))) {
            try { val a = withContext(Dispatchers.IO) { copiar(u) }; por(c, a) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { c.recado = Recado(if (e is IOException) e.message ?: "Não consegui abrir o arquivo." else "Não consegui abrir o arquivo.") }
        }
    }
    fun por(c: ConversaAberta, a: Anexo) { c.anexos = c.anexos + a; guardar(c); tentar(c, a) }

    private fun copiar(u: Uri): Anexo {
        val r = app.contentResolver; var nome = ""; var tam = 0L
        r.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) { nome = it.getString(0) ?: ""; tam = if (it.isNull(1)) 0 else it.getLong(1) } }
        val tipo = r.getType(u) ?: "application/octet-stream"; val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(tipo)
        if (nome.isEmpty()) nome = "arquivo" + (ext?.let { ".$it" } ?: "")
        val foto = tipo == "image/jpeg" || tipo == "image/png" || tipo == "image/webp"
        if (!foto && tam > MAX_BYTES) throw IOException("ArquivoConversa grande demais (máximo 20 MB): $nome")
        val f = novoArquivo(nome.substringAfterLast('.', ext ?: "bin").take(8).filter { it.isLetterOrDigit() })
        r.openInputStream(u)?.use { e -> f.outputStream().use { e.copyTo(it) } } ?: throw IOException("Não consegui abrir $nome.")
        if (foto) diminuir(f)?.let { f.delete(); return Anexo(novoId(), nome.substringBeforeLast('.') + ".jpg", "image/jpeg", it.length(), it) }
        if (f.length() == 0L) { f.delete(); throw IOException("ArquivoConversa vazio: $nome") }
        if (f.length() > MAX_BYTES) { f.delete(); throw IOException("ArquivoConversa grande demais (máximo 20 MB): $nome") }
        return Anexo(novoId(), nome, tipo, f.length(), f)
    }
    /** Foto com mais de 2560 pontos ou 2,5 MB vira um JPEG de até 2048. null = não precisa. */
    private fun diminuir(f: File): File? = runCatching {
        var grande = false
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            val m = maxOf(info.size.width, info.size.height); grande = m > 2560; d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            if (m > 2048) d.setTargetSize(maxOf(1, info.size.width * 2048 / m), maxOf(1, info.size.height * 2048 / m))
        }
        if (!grande && f.length() <= 2.5 * 1024 * 1024) { bmp.recycle(); return null }
        val novo = novoArquivo("jpg"); novo.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }; bmp.recycle()
        if (grande || novo.length() < f.length()) novo else { novo.delete(); null }
    }.getOrNull()

    /** Sobe em segundo plano; na conversa que ainda não existe, espera o envio. */
    fun tentar(c: ConversaAberta, a: Anexo) { if (c.id.isNotEmpty() && envios[a.local]?.isActive != true) envios[a.local] = cs.mv.escopo.launch { enviar(c, a.local) } }
    suspend fun enviar(c: ConversaAberta, local: String) {
        val a = c.anexos.find { it.local == local }?.takeIf { it.meta == null } ?: return
        mudar(c, local) { it.copy(estado = Anexo.Estado.ENVIANDO, progresso = 0f, erro = "") }
        try {
            val r = cs.mv.http.mandar("POST", "/api/hermes/conversas/${c.id}/arquivos", CorpoComProgresso(a.arquivo, a.tipo) { p -> cs.mv.escopo.launch { mudar(c, local) { if (it.estado == Anexo.Estado.ENVIANDO) it.copy(progresso = p) else it } } },
                mapOf("x-nome" to URLEncoder.encode(a.nome, "UTF-8").replace("+", "%20")))
            val corpo = r.corpo
            if (r.status !in 200..299 || corpo == null) throw IOException(corpo?.get("error").obj()?.txt("message")?.ifEmpty { null } ?: "Não consegui enviar (${r.status}).")
            val m = arquivoDe(corpo); withContext(Dispatchers.IO) { runCatching { a.arquivo.copyTo(noCache(m), true) } }
            mudar(c, local) { it.copy(estado = Anexo.Estado.PRONTO, progresso = 1f, meta = m, nome = m.nome, tipo = m.tipo) }; guardar(c)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { mudar(c, local) { it.copy(estado = Anexo.Estado.ERRO, erro = e.message ?: "Falha ao enviar.") } }
    }
    fun tirar(c: ConversaAberta, a: Anexo) {
        envios.remove(a.local)?.cancel(); c.anexos = c.anexos.filter { it.local != a.local }; guardar(c); a.arquivo.delete()
        a.id?.let { id -> cs.mv.escopo.launch { runCatching { cs.mv.http.api("DELETE", "/api/hermes/arquivos/$id") } } }
    }
    fun enviados(c: ConversaAberta, l: List<Anexo>) { for (a in l) { envios.remove(a.local); a.arquivo.delete() }; guardar(c) }

    /* ---------- o que chega ---------- */
    private fun noCache(a: ArquivoConversa) = File(baixados, a.id + "." + a.nome.substringAfterLast('.', "bin").take(8).filter { it.isLetterOrDigit() })
    /** O conteúdo no aparelho. Um arquivo nunca muda, então a cópia serve sempre. */
    suspend fun baixar(a: ArquivoConversa): File = withContext(Dispatchers.IO) {
        val f = noCache(a); if (f.exists() && f.length() == a.tamanho) return@withContext f
        try {
            cs.mv.http.cliente.newCall(Request.Builder().url(endereco(a.id)).build()).esperar().use { r ->
                if (!r.isSuccessful) throw ErroServidor(r.code, "http_${r.code}", if (r.code == 404) "Este arquivo não existe mais." else "Não consegui abrir o arquivo (${r.code}).")
                val t = File(baixados, f.name + ".parte"); t.outputStream().use { r.body.byteStream().copyTo(it) }; t.renameTo(f)
            }
        } catch (e: IOException) { throw SemRede(e) }
        f
    }
    suspend fun salvar(a: ArquivoConversa, destino: Uri) { val f = baixar(a); withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(destino, "wt")!!.use { s -> f.inputStream().use { it.copyTo(s) } } } }
    /** Outro app só lê por um endereço do Android: põe uma cópia em Downloads/Minha Vida (uma vez só) e devolve o endereço dela. */
    private suspend fun publicar(a: ArquivoConversa): Uri {
        val f = baixar(a)
        return withContext(Dispatchers.IO) {
            val r = app.contentResolver; val base = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            prefs.getString("arquivo.publico.${a.id}", null)?.let(Uri::parse)?.let { u -> if (runCatching { r.openFileDescriptor(u, "r")?.close() }.isSuccess) return@withContext u }
            val u = r.insert(base, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, a.nome); put(MediaStore.Downloads.MIME_TYPE, a.tipo); put(MediaStore.Downloads.RELATIVE_PATH, "Download/Minha Vida"); put(MediaStore.Downloads.IS_PENDING, 1) }) ?: throw IOException("Não consegui preparar o arquivo.")
            r.openOutputStream(u)!!.use { s -> f.inputStream().use { it.copyTo(s) } }
            r.update(u, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            prefs.edit { putString("arquivo.publico.${a.id}", u.toString()) }
            u
        }
    }
    suspend fun compartilhar(a: ArquivoConversa): Intent = publicar(a).let { u -> Intent.createChooser(Intent(Intent.ACTION_SEND).setType(a.tipo).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u) }, a.nome) }
    suspend fun abrirFora(a: ArquivoConversa): Intent = Intent(Intent.ACTION_VIEW).setDataAndType(publicar(a), a.tipo).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /* ---------- câmera (o app de câmera do aparelho tira a foto) ---------- */
    fun lugarDaFoto(): Uri? = runCatching { app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "Foto ${horaAgora().replace(':', 'h')}.jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg") }) }.getOrNull()
    /** A foto fica só na conversa: a cópia da galeria sai. */
    suspend fun fotoTirada(c: ConversaAberta, u: Uri, ok: Boolean) { if (ok) juntar(c, listOf(u)); withContext(Dispatchers.IO) { runCatching { app.contentResolver.delete(u, null, null) } } }
}

private class CorpoComProgresso(private val f: File, private val tipo: String, private val aoAndar: (Float) -> Unit) : RequestBody() {
    override fun contentType() = tipo.toMediaTypeOrNull()
    override fun contentLength() = f.length()
    override fun writeTo(sink: BufferedSink) {
        val total = f.length().coerceAtLeast(1); var foi = 0L; var avisado = 0f; val b = ByteArray(32 * 1024)
        f.inputStream().use { e -> while (true) { val n = e.read(b); if (n < 0) break; sink.write(b, 0, n); foi += n; val p = foi.toFloat() / total; if (p - avisado > .05f) { avisado = p; aoAndar(p) } } }
    }
}
