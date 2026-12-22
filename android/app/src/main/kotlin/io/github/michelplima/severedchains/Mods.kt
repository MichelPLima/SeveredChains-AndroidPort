package io.github.michelplima.severedchains

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Importação de mods do Severed Chains pelo seletor do Android (SAF, sem permissões).
 *
 * Aceita um .jar (um mod) ou um .zip de pacote com a mesma estrutura que se extrai ao lado do launch.bat no PC
 * (mods/ com os jars e pastas de dados, como Disc1-4K/ do pacote "Legend of Dragoon HD"). O zip é lido em
 * sequência direto do seletor, sem cópia intermediária: o pacote HD tem 17 GB, todos os arquivos guardados sem
 * compressão. Arquivos soltos na raiz do zip (leia-me) são ignorados e nada sobrescreve as pastas do próprio jogo.
 *
 * Mods que chamam o OpenGL de PC direto (org.lwjgl.opengl) não funcionam no OpenGL ES do Android e travariam o
 * jogo: vão para mods-incompativeis/, onde o jogo não procura (ele só lê os .jar de mods/).
 */
object Mods {
    const val PEDIDO = 4203

    /** Avisos da importação para a tela (chamados na thread da importação). */
    interface Andamento {
        fun copiando(nome: String, copiados: Long, total: Long) {}
    }

    class Resultado {
        var mods = 0
        val incompativeis = mutableListOf<String>()
        var arquivos = 0
        var bytes = 0L
        val recusas = mutableListOf<String>()
    }

    /** Pastas e arquivos do jogo que um pacote nunca pode criar nem sobrescrever */
    private val RESERVADOS = setOf("files", "saves", "isos", "gfx", "lang", "patches", "config", "logs", "tmp", INCOMPATIVEIS)
    private const val INCOMPATIVEIS = "mods-incompativeis"
    /** Pastas de dados criadas pelas importações (fora de mods/), para "Remover mods" apagar */
    private const val LISTA = ".pastas-importadas"
    /** Referência que marca um mod como incompatível com o Android */
    private val OPENGL_DE_PC = "org/lwjgl/opengl/".toByteArray(Charsets.US_ASCII)
    /** Espaço livre que fica sobrando depois da cópia */
    private const val MARGEM_LIVRE = 512L shl 20

    fun pasta(ctx: Context): File = File(Jvm.pastaDoJogo(ctx), "mods")

    private fun pastaIncompativeis(ctx: Context): File = File(Jvm.pastaDoJogo(ctx), INCOMPATIVEIS)

    /** Mods instalados (que o jogo carrega) */
    fun instalados(ctx: Context): Int = pasta(ctx).listFiles { f -> f.isFile && f.name.endsWith(".jar") }?.size ?: 0

    fun incompativeis(ctx: Context): Int = pastaIncompativeis(ctx).listFiles { f -> f.name.endsWith(".jar") }?.size ?: 0

    /** Espaço ocupado pelos mods e pelas pastas de dados importadas */
    fun tamanho(ctx: Context): Long = pastasImportadas(ctx).sumOf { tamanhoDe(it) } + tamanhoDe(pasta(ctx)) + tamanhoDe(pastaIncompativeis(ctx))

    /** O que está instalado, para a tela: mods carregados, os separados por usar OpenGL de PC e as pastas de dados. */
    class Situacao(val instalados: Int, val incompativeis: List<String>, val dados: List<Pair<String, Long>>, val total: Long)

    /** Percorre as pastas de dados (o pacote HD tem milhares de arquivos): rodar fora da thread principal. */
    fun situacao(ctx: Context): Situacao {
        val incompativeis = pastaIncompativeis(ctx).listFiles { f -> f.name.endsWith(".jar") }?.map { it.name.removeSuffix(".jar") }?.sorted() ?: emptyList()
        val dados = pastasImportadas(ctx).filter { it.exists() }.map { it.name to tamanhoDe(it) }
        val total = dados.sumOf { it.second } + tamanhoDe(pasta(ctx)) + tamanhoDe(pastaIncompativeis(ctx))
        return Situacao(instalados(ctx), incompativeis, dados, total)
    }

    fun pedir(activity: Activity) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        activity.startActivityForResult(intent, PEDIDO)
    }

    fun escolhidos(requestCode: Int, resultCode: Int, data: Intent?): List<Uri> {
        if(requestCode != PEDIDO || resultCode != Activity.RESULT_OK || data == null) return emptyList()
        val clip = data.clipData
        if(clip != null) return (0 until clip.itemCount).map { clip.getItemAt(it).uri }
        return listOfNotNull(data.data)
    }

    /** Importa cada arquivo escolhido. Roda fora da thread principal. */
    fun importar(ctx: Context, uris: List<Uri>, andamento: Andamento): Resultado {
        val r = Resultado()
        pasta(ctx).mkdirs()
        Logs.escrever(ctx, "==== Importar mods: ${uris.size} arquivo(s) ====")
        for(uri in uris) {
            val (nome, tamanho) = info(ctx, uri)
            try {
                val livre = Jvm.pastaDoJogo(ctx).usableSpace
                if(tamanho > 0 && livre < tamanho + MARGEM_LIVRE) {
                    r.recusas += "$nome: " + ctx.getString(R.string.mods_recusa_espaco, mb(tamanho + MARGEM_LIVRE), mb(livre))
                    continue
                }
                val entrada = ctx.contentResolver.openInputStream(uri)
                if(entrada == null) {
                    r.recusas += "$nome: " + ctx.getString(R.string.recusa_seletor)
                    continue
                }
                entrada.use {
                    when {
                        nome.endsWith(".jar", ignoreCase = true) -> {
                            gravarJar(ctx, it, nome, r) { copiados -> andamento.copiando(nome, copiados, tamanho) }
                        }
                        nome.endsWith(".zip", ignoreCase = true) -> importarZip(ctx, it, nome, tamanho, r, andamento)
                        else -> r.recusas += "$nome: " + ctx.getString(R.string.mods_recusa_tipo)
                    }
                }
            } catch(e: Exception) {
                Logs.escrever(ctx, "$nome: falha ao importar: ${e.stackTraceToString()}")
                r.recusas += "$nome: " + ctx.getString(R.string.recusa_leitura, (e.message ?: e).toString())
            }
        }
        Logs.escrever(ctx, "Mods: ${r.mods} instalado(s), ${r.incompativeis.size} incompatível(is) ${r.incompativeis}, ${r.arquivos} arquivo(s) de dados, ${mb(r.bytes)} MB")
        return r
    }

    /** Apaga os mods, os incompatíveis separados e as pastas de dados que as importações criaram. */
    fun remover(ctx: Context) {
        for(pasta in pastasImportadas(ctx)) pasta.deleteRecursively()
        pasta(ctx).deleteRecursively()
        pastaIncompativeis(ctx).deleteRecursively()
        File(Jvm.pastaDoJogo(ctx), LISTA).delete()
        Logs.escrever(ctx, "Mods removidos")
    }

    private fun importarZip(ctx: Context, entrada: InputStream, nome: String, tamanho: Long, r: Resultado, andamento: Andamento) {
        val raiz = Jvm.pastaDoJogo(ctx)
        val novasPastas = mutableSetOf<String>()
        // O total do andamento é o tamanho do zip; o que conta é o que já saiu dele
        val contador = Contador(BufferedInputStream(entrada, 1 shl 20))
        val antes = r.mods + r.incompativeis.size
        ZipInputStream(contador).use { zip ->
            while(true) {
                val item = zip.nextEntry ?: break
                if(item.isDirectory) continue
                val caminho = limpar(item.name) ?: continue
                val partes = caminho.split('/')
                val aviso = { _: Long -> andamento.copiando(nome, contador.lidos, tamanho) }

                // mods/x.jar ou x.jar solto na raiz: um mod
                if(caminho.endsWith(".jar", ignoreCase = true) && (partes.size == 1 || (partes.size == 2 && partes[0].equals("mods", ignoreCase = true)))) {
                    gravarJar(ctx, zip, partes.last(), r, aviso)
                    continue
                }
                // Outros arquivos soltos na raiz (leia-me) e qualquer coisa nas pastas do jogo: ignorados
                if(partes.size == 1 || partes[0].lowercase() in RESERVADOS || partes[0].equals("mods", ignoreCase = true)) continue

                val destino = File(raiz, caminho)
                if(!destino.canonicalPath.startsWith(raiz.canonicalPath + File.separator)) continue
                destino.parentFile?.mkdirs()
                novasPastas += partes[0]
                r.bytes += copiar(zip, destino, aviso)
                r.arquivos++
            }
        }
        registrarPastas(ctx, novasPastas)
        if(r.mods + r.incompativeis.size == antes && novasPastas.isEmpty()) r.recusas += "$nome: " + ctx.getString(R.string.mods_recusa_vazio)
    }

    /** Grava um jar em mods/ (ou em mods-incompativeis/, se chama o OpenGL de PC), passando por .parte. */
    private fun gravarJar(ctx: Context, entrada: InputStream, nome: String, r: Resultado, aviso: (Long) -> Unit) {
        val arquivo = File(nome).name
        pasta(ctx).mkdirs()
        val parte = File(pasta(ctx), "$arquivo.parte")
        try {
            r.bytes += copiar(entrada, parte, aviso)
            val incompativel = usaOpenGlDePc(parte)
            val destino = File(if(incompativel) pastaIncompativeis(ctx).apply { mkdirs() } else pasta(ctx), arquivo)
            // Uma versão nova do mesmo jar pode mudar de pasta: tira a anterior das duas
            File(pasta(ctx), arquivo).delete()
            File(pastaIncompativeis(ctx), arquivo).delete()
            if(!parte.renameTo(destino)) throw java.io.IOException(ctx.getString(R.string.recusa_gravar, destino.name))
            if(incompativel) r.incompativeis += arquivo.removeSuffix(".jar") else r.mods++
        } finally {
            parte.delete()
        }
    }

    /** O jar tem classes que chamam org.lwjgl.opengl (OpenGL de PC)? */
    private fun usaOpenGlDePc(jar: File): Boolean {
        ZipFile(jar).use { z ->
            for(item in z.entries()) {
                if(!item.name.endsWith(".class")) continue
                val bytes = z.getInputStream(item).use { it.readBytes() }
                if(contem(bytes, OPENGL_DE_PC)) return true
            }
        }
        return false
    }

    private fun contem(dados: ByteArray, alvo: ByteArray): Boolean {
        outer@ for(i in 0..dados.size - alvo.size) {
            for(j in alvo.indices) if(dados[i + j] != alvo[j]) continue@outer
            return true
        }
        return false
    }

    /** Caminho relativo seguro dentro do zip (barras normais, sem raiz nem ".."), ou null. */
    private fun limpar(nome: String): String? {
        val partes = nome.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if(partes.isEmpty() || partes.any { it == ".." }) return null
        return partes.joinToString("/")
    }

    private fun copiar(entrada: InputStream, destino: File, aviso: (Long) -> Unit): Long {
        var copiados = 0L
        var ultimoAviso = 0L
        destino.outputStream().use { saida ->
            val buf = ByteArray(1 shl 20)
            while(true) {
                val n = entrada.read(buf)
                if(n < 0) break
                saida.write(buf, 0, n)
                copiados += n
                val agora = System.nanoTime()
                if(agora - ultimoAviso > 200_000_000L) {
                    ultimoAviso = agora
                    aviso(copiados)
                }
            }
        }
        return copiados
    }

    private fun registrarPastas(ctx: Context, novas: Set<String>) {
        if(novas.isEmpty()) return
        val lista = File(Jvm.pastaDoJogo(ctx), LISTA)
        val todas = (if(lista.isFile) lista.readLines().filter { it.isNotBlank() } else emptyList()).toSortedSet()
        todas += novas
        lista.writeText(todas.joinToString("\n"))
    }

    private fun pastasImportadas(ctx: Context): List<File> {
        val lista = File(Jvm.pastaDoJogo(ctx), LISTA)
        if(!lista.isFile) return emptyList()
        return lista.readLines().filter { it.isNotBlank() && it.lowercase() !in RESERVADOS && it != "mods" && !it.contains('/') && it != ".." }
            .map { File(Jvm.pastaDoJogo(ctx), it) }
    }

    private fun tamanhoDe(f: File): Long = if(f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun info(ctx: Context, uri: Uri): Pair<String, Long> {
        var nome = uri.lastPathSegment ?: uri.toString()
        var tamanho = -1L
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if(c.moveToFirst()) {
                c.getString(0)?.let { nome = it }
                if(!c.isNull(1)) tamanho = c.getLong(1)
            }
        }
        return nome to tamanho
    }

    fun mb(bytes: Long) = bytes shr 20

    /** Conta os bytes lidos do zip, para o andamento */
    private class Contador(private val dentro: InputStream) : InputStream() {
        @Volatile var lidos = 0L
        override fun read(): Int = dentro.read().also { if(it >= 0) lidos++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = dentro.read(b, off, len).also { if(it > 0) lidos += it }
        override fun close() = dentro.close()
    }
}
