package io.github.michelplima.severedchains

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream

/**
 * Importação dos 4 discos do jogo pelo seletor do Android (SAF, sem permissões).
 *
 * Os arquivos originais só são lidos. As cópias vão para isos/discoN.bin na pasta do jogo, onde o Unpacker
 * procura os discos a cada abertura (ele exige os 4 sempre, não só na primeira extração).
 *
 * O disco é identificado pelo conteúdo, com a mesma leitura do Unpacker.getIsoReader: .bin cru (2352 bytes
 * por setor), PVD do ISO 9660 no setor 16, sistema "PLAYSTATION" e o ID do volume (SCUS94491...).
 */
object Discos {
    const val PEDIDO = 4202
    /** Trocar um disco só: PEDIDO_UM + índice do disco (0 a 3) */
    const val PEDIDO_UM = 4210

    /** Unpacker.DISK_IDS: discos 1 a 4 da versão americana (NTSC-U), a única que o jogo aceita */
    val IDS = listOf("SCUS94491", "SCUS94584", "SCUS94585", "SCUS94586")

    /** Um arquivo escolhido no seletor, já conferido: [indice] do disco ou o [motivo] da recusa. */
    class Escolhido(val uri: Uri, val nome: String, val tamanho: Long, val indice: Int?, val motivo: String?)

    /** Avisos da importação para a tela (chamados na thread da importação). */
    interface Andamento {
        fun conferindo(nome: String) {}
        fun copiando(indice: Int, copiados: Long, total: Long) {}
        fun importado(indice: Int, novo: Boolean) {}
        fun recusado(nome: String, motivo: String) {}
    }
    /** IsoReader.SECTOR_SIZE */
    private const val SETOR = 2352
    /** Unpacker.PVD_SECTOR */
    private const val SETOR_PVD = 16
    /** O Unpacker pula 12 bytes de sync e mais 12 (cabeçalho + subcabeçalho do modo 2) antes do PVD */
    private const val INICIO_PVD = SETOR_PVD * SETOR + 24
    /** Lido antes de decidir: até o fim do PVD (o Unpacker exige pelo menos PVD_SECTOR + 1 setores) */
    private const val CABECALHO = (SETOR_PVD + 1) * SETOR
    /** Espaço livre que fica sobrando depois da cópia (o jogo ainda extrai arquivos e grava saves) */
    private const val MARGEM_LIVRE = 512L shl 20

    fun pasta(ctx: Context): File = File(Jvm.pastaDoJogo(ctx), "isos")

    fun arquivo(ctx: Context, indice: Int): File = File(pasta(ctx), "disco${indice + 1}.bin")

    fun todos(ctx: Context): Boolean = IDS.indices.all { arquivo(ctx, it).isFile }

    /** Tamanho da cópia do disco, ou -1 se ele não foi importado. */
    fun tamanho(ctx: Context, indice: Int): Long = arquivo(ctx, indice).let { if(it.isFile) it.length() else -1 }

    /** O jogo já extraiu os arquivos dos discos (Unpacker grava files/version no fim). */
    fun extraidos(ctx: Context): Boolean = marcaDaExtracao(ctx).isFile

    private fun marcaDaExtracao(ctx: Context) = File(Jvm.pastaDoJogo(ctx), "files/version")

    /**
     * Faz o jogo extrair os discos de novo na próxima abertura. O Unpacker só refaz a extração quando files/version
     * não bate com a versão dele: sem isso, um disco trocado (ex.: pelo traduzido) continuaria com os arquivos antigos.
     */
    fun invalidarExtracao(ctx: Context) {
        if(marcaDaExtracao(ctx).delete()) Logs.escrever(ctx, "Discos mudaram: extração marcada para refazer")
    }

    /** Nome do arquivo de onde a cópia do disco veio (ex.: "LoD Disc 1 (PT-BR).bin"), se o app gravou. */
    fun origem(ctx: Context, indice: Int): String? = arquivoOrigem(ctx, indice).takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }

    private fun arquivoOrigem(ctx: Context, indice: Int) = File(pasta(ctx), "disco${indice + 1}.origem")

    /** Apaga a cópia do disco (o original não é tocado). */
    fun apagar(ctx: Context, indice: Int) {
        arquivo(ctx, indice).delete()
        arquivoOrigem(ctx, indice).delete()
        invalidarExtracao(ctx)
        Logs.escrever(ctx, "Disco ${indice + 1} apagado")
    }

    /** "SCUS94491" -> "SCUS-94491", como na lombada */
    fun codigo(indice: Int): String = IDS[indice].let { it.substring(0, 4) + "-" + it.substring(4) }

    /** Ex.: "Discos: 1 ✓  2 ✓  3 –  4 –" */
    fun resumo(ctx: Context): String = ctx.getString(R.string.discos_resumo) + ": " + IDS.indices.joinToString("  ") { "${it + 1} " + if(arquivo(ctx, it).isFile) "✓" else "–" }

    fun pedir(activity: Activity) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // .bin não tem tipo MIME padrão (cada provedor informa um)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        activity.startActivityForResult(intent, PEDIDO)
    }

    /** Seletor para um disco só ([indice]), que substitui a cópia atual. */
    fun pedirUm(activity: Activity, indice: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        activity.startActivityForResult(intent, PEDIDO_UM + indice)
    }

    /** Arquivos escolhidos no seletor (um ou vários); vazio se não for o nosso pedido ou se cancelou. */
    fun escolhidos(requestCode: Int, resultCode: Int, data: Intent?): List<Uri> {
        if(requestCode != PEDIDO || resultCode != Activity.RESULT_OK || data == null) return emptyList()
        return uris(data)
    }

    /** Pedido de troca de um disco: o índice do disco e o arquivo escolhido, ou null. */
    fun escolhidoUm(requestCode: Int, resultCode: Int, data: Intent?): Pair<Int, Uri>? {
        if(requestCode !in PEDIDO_UM until PEDIDO_UM + IDS.size || resultCode != Activity.RESULT_OK || data == null) return null
        return uris(data).firstOrNull()?.let { (requestCode - PEDIDO_UM) to it }
    }

    private fun uris(data: Intent): List<Uri> {
        val clip = data.clipData
        if(clip != null) return (0 until clip.itemCount).map { clip.getItemAt(it).uri }
        return listOfNotNull(data.data)
    }

    /** Lê o começo de cada arquivo e diz qual disco é (ou por que não serve). Rápido; roda fora da thread principal. */
    fun conferir(ctx: Context, uris: List<Uri>, andamento: Andamento): List<Escolhido> {
        Logs.escrever(ctx, "==== Importar discos: ${uris.size} arquivo(s) ====")
        return uris.map { uri ->
            val (nome, tamanho) = info(ctx, uri)
            andamento.conferindo(nome)
            try {
                val cabecalho = ByteArray(CABECALHO)
                val lidos = ctx.contentResolver.openInputStream(uri)?.use { lerAte(it, cabecalho) }
                if(lidos == null) {
                    Escolhido(uri, nome, tamanho, null, ctx.getString(R.string.recusa_seletor))
                } else {
                    when(val r = identificar(ctx, cabecalho, lidos)) {
                        is Int -> Escolhido(uri, nome, tamanho, r, null)
                        else -> Escolhido(uri, nome, tamanho, null, r.toString())
                    }
                }
            } catch(e: Exception) {
                Escolhido(uri, nome, tamanho, null, ctx.getString(R.string.recusa_leitura, (e.message ?: e).toString()))
            }
        }
    }

    /**
     * Copia os discos conferidos. Um disco que já existe só é trocado se estiver em [substituir]; senão fica o atual.
     * Se algum disco mudou depois da extração, o jogo extrai de novo na próxima abertura. Roda fora da thread principal.
     */
    fun copiar(ctx: Context, escolhidos: List<Escolhido>, substituir: Set<Int>, andamento: Andamento) {
        pasta(ctx).mkdirs()
        var mudou = false
        for(e in escolhidos) {
            val indice = e.indice
            if(indice == null) {
                recusar(ctx, andamento, e.nome, e.motivo ?: "")
                continue
            }
            if(arquivo(ctx, indice).isFile && indice !in substituir) {
                Logs.escrever(ctx, "${e.nome}: disco ${indice + 1} já importado, mantido")
                andamento.importado(indice, novo = false)
                continue
            }
            try {
                val copiou = ctx.contentResolver.openInputStream(e.uri)?.use { copiarUm(ctx, it, e.nome, e.tamanho, indice, andamento) }
                if(copiou == null) recusar(ctx, andamento, e.nome, ctx.getString(R.string.recusa_seletor))
                if(copiou == true) mudou = true
            } catch(x: Exception) {
                recusar(ctx, andamento, e.nome, ctx.getString(R.string.recusa_leitura, (x.message ?: x).toString()))
            }
        }
        if(mudou) invalidarExtracao(ctx)
        Logs.escrever(ctx, resumo(ctx))
    }

    private fun recusar(ctx: Context, andamento: Andamento, nome: String, motivo: String) {
        Logs.escrever(ctx, "$nome: ignorado, $motivo")
        andamento.recusado(nome, motivo)
    }

    /** Copia um disco já identificado; true se a cópia foi gravada. */
    private fun copiarUm(ctx: Context, entrada: InputStream, nome: String, tamanho: Long, indice: Int, andamento: Andamento): Boolean {
        val destino = arquivo(ctx, indice)
        // A cópia nova é gravada inteira antes de apagar a antiga: precisa do espaço todo livre
        val livre = pasta(ctx).usableSpace
        if(tamanho > 0 && livre < tamanho + MARGEM_LIVRE) {
            recusar(ctx, andamento, nome, ctx.getString(R.string.recusa_espaco, indice + 1, mb(tamanho + MARGEM_LIVRE), mb(livre)))
            return false
        }

        // Cópia em .parte e troca no fim: o Unpacker nunca vê um disco pela metade
        val parte = File(destino.path + ".parte")
        val inicio = System.nanoTime()
        var copiados = 0L
        andamento.copiando(indice, copiados, tamanho)
        try {
            parte.outputStream().use { saida ->
                val buf = ByteArray(1 shl 20)
                var ultimoAviso = 0L
                while(true) {
                    val n = entrada.read(buf)
                    if(n < 0) break
                    saida.write(buf, 0, n)
                    copiados += n
                    val agora = System.nanoTime()
                    if(agora - ultimoAviso > 200_000_000L) {
                        ultimoAviso = agora
                        andamento.copiando(indice, copiados, tamanho)
                    }
                }
            }
        } catch(e: Exception) {
            parte.delete()
            throw e
        }
        if(tamanho > 0 && copiados != tamanho) {
            parte.delete()
            recusar(ctx, andamento, nome, ctx.getString(R.string.recusa_incompleta, copiados, tamanho))
            return false
        }
        if(destino.exists()) destino.delete()
        if(!parte.renameTo(destino)) {
            parte.delete()
            recusar(ctx, andamento, nome, ctx.getString(R.string.recusa_gravar, destino.name))
            return false
        }
        arquivoOrigem(ctx, indice).writeText(nome)
        val segundos = (System.nanoTime() - inicio) / 1e9
        Logs.escrever(ctx, "$nome: disco ${indice + 1} (${IDS[indice]}) importado, ${mb(copiados)} MB em ${"%.1f".format(segundos)} s")
        andamento.importado(indice, novo = true)
        return true
    }

    /** Índice do disco (0 a 3) ou o motivo da recusa (para a tela e o log). */
    private fun identificar(ctx: Context, c: ByteArray, lidos: Int): Any {
        // trim como o String.trim() do Java (tira tudo <= ' ', inclusive \0); o trim() do Kotlin não tira \0
        fun texto(de: Int, n: Int) = String(c, INICIO_PVD + de, n, Charsets.US_ASCII).trim { it <= ' ' }
        val pvd = lidos >= CABECALHO && c[INICIO_PVD].toInt() == 1 && texto(1, 5) == "CD001" && c[INICIO_PVD + 6].toInt() == 1
        if(!pvd) {
            // Só para explicar a recusa: formatos comuns em coleções de ROMs que o jogo não lê
            if(lidos >= 4 && String(c, 0, 4, Charsets.US_ASCII) == "\u0000PBP") return ctx.getString(R.string.recusa_pbp)
            if(lidos >= 8 && String(c, 0, 8, Charsets.US_ASCII) == "MComprHD") return ctx.getString(R.string.recusa_chd)
            if(lidos >= 16 * 2048 + 6 && c[16 * 2048].toInt() == 1 && String(c, 16 * 2048 + 1, 5, Charsets.US_ASCII) == "CD001") {
                return ctx.getString(R.string.recusa_iso)
            }
            if(lidos < CABECALHO) return ctx.getString(R.string.recusa_pequeno, lidos)
            return ctx.getString(R.string.recusa_nao_bin)
        }
        // Mesmos offsets do Unpacker (7 e 39: ele lê o byte 7, que é zero, junto com o sistema)
        val sistema = texto(7, 32)
        if(sistema != "PLAYSTATION") return ctx.getString(R.string.recusa_nao_playstation, sistema)
        val id = texto(39, 32)
        val i = IDS.indexOf(id)
        if(i < 0) return ctx.getString(R.string.recusa_outro_disco, id)
        return i
    }

    /** Lê até encher [buf] ou acabar o arquivo; devolve quantos bytes leu. */
    private fun lerAte(entrada: InputStream, buf: ByteArray): Int {
        var total = 0
        while(total < buf.size) {
            val n = entrada.read(buf, total, buf.size - total)
            if(n < 0) break
            total += n
        }
        return total
    }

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

    private fun mb(bytes: Long) = bytes shr 20
}
