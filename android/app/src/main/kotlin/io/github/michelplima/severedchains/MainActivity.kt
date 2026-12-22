package io.github.michelplima.severedchains

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * Launcher em duas colunas, no estilo de menu de console: à esquerda o logo e o menu (Jogar, Discos, Mods,
 * Atualizações, Ajustes); à direita a janela da seção do item focado. A/toque num item entra na janela, o
 * direcional para a esquerda volta ao menu. Tudo navegável pelo direcional do Odin.
 */
class MainActivity : Activity() {
    private enum class Secao { JOGAR, DISCOS, MODS, ATUALIZACOES, AJUSTES }

    private lateinit var logo: ImageView
    private val itens = LinkedHashMap<Secao, ItemMenu>()
    private val paineis = HashMap<Secao, View>()
    private var secao = Secao.JOGAR
    private lateinit var titulo: TextView
    private lateinit var detalhe: TextView
    private lateinit var mensagem: TextView
    private lateinit var rodape: TextView

    // Resumo (Jogar)
    private lateinit var resumoOrbes: List<ImageView>
    private lateinit var resumoDiscos: TextView
    private lateinit var resumoMods: TextView
    private lateinit var resumoVersao: TextView

    // Discos
    private lateinit var linhas: List<LinhaDisco>
    private lateinit var importarVarios: Button

    // Mods
    private lateinit var modsResumo: TextView
    private lateinit var modsDetalhes: TextView
    private lateinit var importarMods: Button
    private lateinit var removerMods: Button
    private var situacaoMods: Mods.Situacao? = null
    private var geracaoMods = 0

    // Atualizações
    private lateinit var estadoAtualizacao: TextView
    private lateinit var botaoAtualizar: Button
    private lateinit var botaoCanal: Button
    private lateinit var notas: TextView

    // Ajustes
    private lateinit var botaoIdioma: Button

    @Volatile private var ocupado = false
    /** Versão nova encontrada no canal escolhido (null = em dia ou ainda não verificado) */
    private var disponivel: Atualizacao.Versao? = null
    @Volatile private var verificando = false

    private fun dp(v: Float) = Visual.dp(this, v)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Idioma.contexto(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(montar())
        Visual.telaCheia(this)
        carregarLogo()
        atualizarDiscos()
        atualizarMods()
        mostrarSituacao()
        mostrarAtualizacao()
        focoInicial()
    }

    override fun onResume() {
        super.onResume()
        if(!ocupado) {
            atualizarDiscos()
            mostrarSituacao()
            if(Atualizacao.verificacaoVencida(this)) verificarAtualizacao()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // As barras do sistema voltam depois do seletor de arquivos e de diálogos
        if(hasFocus) Visual.telaCheia(this)
    }

    // ---- Montagem da tela ----

    private fun montar(): View {
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Visual.fundoTela(this@MainActivity)
            setPadding(dp(28f), dp(16f), dp(28f), dp(14f))
        }
        raiz.addView(colunaDoMenu(), LinearLayout.LayoutParams(0, MATCH_PARENT, 0.85f))
        raiz.addView(janela(), LinearLayout.LayoutParams(0, MATCH_PARENT, 1.4f).apply { marginStart = dp(24f) })
        return raiz
    }

    private fun colunaDoMenu(): View {
        val coluna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        logo = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            maxHeight = (resources.displayMetrics.heightPixels * 0.27f).toInt()
            contentDescription = "The Legend of Dragoon: Severed Chains"
        }
        coluna.addView(logo, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4f) })
        coluna.addView(Visual.texto(this, getString(R.string.subtitulo), 11.5f, Visual.TEXTO_SECUNDARIO, Visual.SERIFA).apply {
            letterSpacing = 0.4f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(2f) })
        coluna.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val menu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val rotulos = mapOf(
            Secao.JOGAR to getString(R.string.jogar),
            Secao.DISCOS to getString(R.string.menu_discos),
            Secao.MODS to getString(R.string.menu_mods),
            Secao.ATUALIZACOES to getString(R.string.menu_atualizacoes),
            Secao.AJUSTES to getString(R.string.menu_ajustes),
        )
        for((s, rotulo) in rotulos) {
            val item = ItemMenu(this, rotulo, principal = s == Secao.JOGAR).apply {
                id = View.generateViewId()
                setOnFocusChangeListener { _, foco -> if(foco) mostrar(s) }
                setOnClickListener { escolher(s) }
            }
            itens[s] = item
            menu.addView(item, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(if(s == Secao.JOGAR) 0f else 4f) })
            if(s == Secao.JOGAR) menu.addView(View(this), LinearLayout.LayoutParams(1, dp(6f)))
        }
        // Nas pontas do menu, cima/baixo param ali (senão o foco pularia para dentro da janela)
        itens.values.first().let { it.nextFocusUpId = it.id }
        itens.values.last().let { it.nextFocusDownId = it.id }
        coluna.addView(menu, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        coluna.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        rodape = Visual.texto(this, "", 12f, Visual.TEXTO_SECUNDARIO).apply { alpha = 0.75f }
        coluna.addView(rodape, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(16f) })

        // Rola se a tela for baixa demais (telas menores, texto grande)
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            isFocusable = false
            addView(coluna, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun janela(): View {
        val janela = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Visual.janela(this@MainActivity)
            setPadding(dp(22f), dp(16f), dp(22f), dp(16f))
        }
        val cabecalho = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titulo = Visual.texto(this, "", 15f, Visual.OURO, Visual.SERIFA_NEGRITO).apply { letterSpacing = 0.3f }
        cabecalho.addView(titulo, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        detalhe = Visual.texto(this, "", 13f, Visual.TEXTO_SECUNDARIO)
        cabecalho.addView(detalhe)
        janela.addView(cabecalho)
        janela.addView(Visual.divisor(this), LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { topMargin = dp(8f); bottomMargin = dp(8f) })

        val conteudo = Conteudo(this)
        paineis[Secao.JOGAR] = painelResumo()
        paineis[Secao.DISCOS] = rolavel(painelDiscos())
        paineis[Secao.MODS] = rolavel(painelMods())
        paineis[Secao.ATUALIZACOES] = rolavel(painelAtualizacoes())
        paineis[Secao.AJUSTES] = rolavel(painelAjustes())
        for(p in paineis.values) {
            p.visibility = View.GONE
            conteudo.addView(p, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        janela.addView(conteudo, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        janela.addView(Visual.divisor(this), LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { topMargin = dp(8f); bottomMargin = dp(8f) })
        mensagem = Visual.texto(this, "", 13.5f, Visual.TEXTO_SECUNDARIO).apply {
            setLineSpacing(0f, 1.1f)
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
        }
        janela.addView(mensagem, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return janela
    }

    private fun rolavel(v: View): View = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        // Só os itens de dentro recebem foco (a ScrollView rola até o item focado)
        isFocusable = false
        addView(v, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun linhaResumo(rotulo: String, valor: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(7f), 0, dp(7f))
        addView(Visual.texto(this@MainActivity, rotulo, 15f, Visual.TEXTO_SECUNDARIO, Visual.SERIFA), LinearLayout.LayoutParams(dp(110f), WRAP_CONTENT))
        addView(valor, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private fun painelResumo(): View {
        val p = vertical()
        val discos = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        resumoOrbes = Discos.IDS.indices.map {
            ImageView(this).apply { setImageResource(R.drawable.orbe) }.also { o ->
                discos.addView(o, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(6f) })
            }
        }
        resumoDiscos = Visual.texto(this, "", 15f, Visual.TEXTO)
        discos.addView(resumoDiscos, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6f) })
        p.addView(linhaResumo(getString(R.string.discos_resumo), discos))
        resumoMods = Visual.texto(this, "", 15f, Visual.TEXTO)
        p.addView(linhaResumo(getString(R.string.resumo_mods), resumoMods))
        resumoVersao = Visual.texto(this, "", 15f, Visual.TEXTO)
        p.addView(linhaResumo(getString(R.string.resumo_versao), resumoVersao))
        return p
    }

    private fun painelDiscos(): View {
        val p = vertical()
        linhas = Discos.IDS.indices.map { i ->
            LinhaDisco(this, i).apply { setOnClickListener { acoesDoDisco(i) } }
        }
        for(linha in linhas) p.addView(linha, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(3f) })
        val rodapeDiscos = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        rodapeDiscos.addView(Visual.texto(this, getString(R.string.discos_dica), 12.5f, Visual.TEXTO_SECUNDARIO), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        importarVarios = Visual.botao(this, getString(R.string.importar_varios)) { if(!ocupado) Discos.pedir(this) }
        rodapeDiscos.addView(importarVarios, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12f) })
        p.addView(rodapeDiscos, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10f) })
        return p
    }

    private fun painelMods(): View {
        val p = vertical()
        modsResumo = Visual.texto(this, "", 15f, Visual.TEXTO)
        p.addView(modsResumo)
        val botoes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        importarMods = Visual.botao(this, getString(R.string.importar_mods)) { if(!ocupado) Mods.pedir(this) }
        removerMods = Visual.botao(this, getString(R.string.remover_mods)) { confirmarRemoverMods() }
        botoes.addView(importarMods)
        botoes.addView(removerMods, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12f) })
        p.addView(botoes, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12f) })
        p.addView(Visual.texto(this, getString(R.string.msg_mods_ativar), 13f, Visual.TEXTO_SECUNDARIO),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12f) })
        modsDetalhes = Visual.texto(this, "", 13f, Visual.TEXTO_SECUNDARIO).apply { setLineSpacing(0f, 1.15f) }
        p.addView(modsDetalhes, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10f) })
        return p
    }

    private fun painelAtualizacoes(): View {
        val p = vertical()
        estadoAtualizacao = Visual.texto(this, "", 15f, Visual.TEXTO)
        p.addView(estadoAtualizacao)
        val botoes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        botaoAtualizar = Visual.botao(this, "") { acaoAtualizacao() }
        botaoCanal = Visual.botao(this, "") { trocarCanal() }
        botoes.addView(botaoAtualizar)
        botoes.addView(botaoCanal, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12f) })
        p.addView(botoes, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12f) })
        notas = Visual.texto(this, "", 13f, Visual.TEXTO_SECUNDARIO).apply {
            setLineSpacing(0f, 1.15f)
            maxLines = 14
            ellipsize = TextUtils.TruncateAt.END
        }
        p.addView(notas, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14f) })
        return p
    }

    private fun painelAjustes(): View {
        val p = vertical()
        fun linha(botao: Button, descricao: String): TextView {
            val texto = Visual.texto(this, descricao, 13f, Visual.TEXTO_SECUNDARIO)
            p.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(botao, LinearLayout.LayoutParams(dp(170f), WRAP_CONTENT))
                addView(texto, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(16f) })
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10f) })
            return texto
        }
        botaoIdioma = Visual.botao(this, getString(R.string.idioma)) { if(!ocupado) Idioma.mostrarEscolha(this) }
        linha(botaoIdioma, getString(R.string.ajuste_idioma_desc, Idioma.nome(this, Idioma.atual(this))))
        linha(Visual.botao(this, getString(R.string.salvar_log)) { SalvarLog.pedir(this) }, getString(R.string.ajuste_log_desc))
        linha(Visual.botao(this, getString(R.string.diagnostico)) {
            if(!ocupado) startActivity(Intent(this, DiagnosticoActivity::class.java))
        }, getString(R.string.ajuste_diag_desc))
        linha(Visual.botao(this, getString(R.string.creditos)) {
            if(!ocupado) startActivity(Intent(this, CreditosActivity::class.java))
        }, getString(R.string.ajuste_creditos_desc))
        return p
    }

    private fun carregarLogo() {
        val largura = (resources.displayMetrics.widthPixels * 0.4f).toInt()
        Thread {
            val bmp = Visual.carregarLogo(this, largura)
            if(bmp != null) runOnUiThread { logo.setImageBitmap(bmp) }
        }.start()
    }

    // ---- Navegação ----

    /** Mostra a janela da seção (o foco no menu já troca a seção). */
    private fun mostrar(s: Secao) {
        secao = s
        for((k, p) in paineis) p.visibility = if(k == s) View.VISIBLE else View.GONE
        for((k, item) in itens) item.isActivated = k == s
        titulo.text = getString(when(s) {
            Secao.JOGAR -> R.string.titulo_resumo
            Secao.DISCOS -> R.string.discos_titulo
            Secao.MODS -> R.string.titulo_mods
            Secao.ATUALIZACOES -> R.string.titulo_atualizacoes
            Secao.AJUSTES -> R.string.titulo_ajustes
        })
        atualizarDetalhe()
    }

    private fun atualizarDetalhe() {
        detalhe.text = when(secao) {
            Secao.DISCOS -> getString(R.string.discos_contagem, linhas.count { Discos.tamanho(this, it.indice) >= 0 }, linhas.size)
            Secao.MODS -> situacaoMods?.let { gb(it.total) } ?: ""
            Secao.ATUALIZACOES -> getString(R.string.atualizacao_canal, nomeCanal(Atualizacao.canal(this)))
            else -> ""
        }
    }

    /** A/toque num item: Jogar abre o jogo; os outros entram na janela da seção (no toque, só mostram). */
    private fun escolher(s: Secao) {
        mostrar(s)
        if(s == Secao.JOGAR) {
            jogar()
            return
        }
        val painel = paineis[s] ?: return
        if(!painel.isInTouchMode) painel.requestFocus()
    }

    /** Jogar se os discos estão prontos, senão Discos. "Foco padrão" vale também quando o app abriu pelo toque */
    private fun focoInicial() {
        val alvo = if(Discos.todos(this)) Secao.JOGAR else Secao.DISCOS
        for((s, item) in itens) item.isFocusedByDefault = s == alvo
        mostrar(alvo)
        itens[alvo]?.requestFocus()
    }

    /**
     * Área das janelas: o direcional para a esquerda saindo da janela volta ao item do menu da seção aberta (e não
     * a um item vizinho, o que trocaria a seção); para cima, baixo e direita o foco não sai da janela.
     */
    private inner class Conteudo(ctx: Context) : FrameLayout(ctx) {
        override fun focusSearch(focused: View?, direction: Int): View? {
            val achado = super.focusSearch(focused, direction)
            if(achado != null && dentro(achado)) return achado
            return if(direction == View.FOCUS_LEFT) itens[secao] else null
        }

        private fun dentro(v: View): Boolean {
            var p = v.parent
            while(p != null) {
                if(p === this) return true
                p = p.parent
            }
            return false
        }
    }

    // ---- Estado ----

    private fun atualizarDiscos() {
        var n = 0
        for(linha in linhas) {
            val t = Discos.tamanho(this, linha.indice)
            linha.mostrar(t, Discos.origem(this, linha.indice))
            linha.isEnabled = !ocupado
            val orbe = resumoOrbes[linha.indice]
            if(t >= 0) {
                n++
                orbe.clearColorFilter()
                orbe.alpha = 1f
            } else {
                orbe.colorFilter = Visual.APAGADO
                orbe.alpha = 0.3f
            }
        }
        val contagem = getString(R.string.discos_contagem, n, linhas.size)
        resumoDiscos.text = contagem
        resumoDiscos.setTextColor(if(n == linhas.size) Visual.OURO else Visual.TEXTO)
        itens[Secao.DISCOS]?.selo?.text = "$n/${linhas.size}"
        importarVarios.isEnabled = !ocupado
        botaoIdioma.isEnabled = !ocupado
        botaoAtualizar.isEnabled = !ocupado && !verificando
        botaoCanal.isEnabled = !ocupado && !verificando
        importarMods.isEnabled = !ocupado
        removerMods.isEnabled = !ocupado && situacaoMods.let { it == null || it.instalados > 0 || it.incompativeis.isNotEmpty() || it.dados.isNotEmpty() }
        atualizarDetalhe()
    }

    /** Contagem na hora; espaço e detalhes calculados fora da thread principal (o pacote HD tem milhares de arquivos). */
    private fun atualizarMods() {
        val n = Mods.instalados(this)
        itens[Secao.MODS]?.selo?.text = if(n > 0) n.toString() else ""
        resumoMods.text = if(n > 0) getString(R.string.resumo_mods_valor, n) else getString(R.string.resumo_mods_nenhum)
        modsResumo.text = if(n > 0) getString(R.string.mods_instalados, n, getString(R.string.mods_calculando)) else getString(R.string.mods_nenhum_painel)
        val geracao = ++geracaoMods
        Thread {
            val s = Mods.situacao(this)
            runOnUiThread {
                if(geracao != geracaoMods) return@runOnUiThread
                situacaoMods = s
                mostrarMods(s)
            }
        }.start()
    }

    private fun mostrarMods(s: Mods.Situacao) {
        val vazio = s.instalados == 0 && s.incompativeis.isEmpty() && s.dados.isEmpty()
        modsResumo.text = if(vazio) getString(R.string.mods_nenhum_painel) else getString(R.string.mods_instalados, s.instalados, gb(s.total))
        val partes = mutableListOf<String>()
        if(s.incompativeis.isNotEmpty()) partes += getString(R.string.mods_separados, s.incompativeis.joinToString(", "))
        if(s.dados.isNotEmpty()) {
            partes += getString(R.string.mods_dados) + "\n" + s.dados.joinToString("\n") { (nome, bytes) -> "   $nome · ${gb(bytes)}" }
        }
        modsDetalhes.text = partes.joinToString("\n\n")
        modsDetalhes.visibility = if(partes.isEmpty()) View.GONE else View.VISIBLE
        removerMods.isEnabled = !ocupado && !vazio
        atualizarDetalhe()
    }

    private fun gb(bytes: Long) = "%.1f GB".format(bytes / 1073741824.0)

    private fun definirOcupado(sim: Boolean) {
        ocupado = sim
        atualizarDiscos()
    }

    private fun mostrarMensagem(texto: String, cor: Int = Visual.TEXTO_SECUNDARIO) {
        mensagem.text = texto
        mensagem.setTextColor(cor)
    }

    private fun mostrarSituacao() {
        when {
            ultimaSessaoComErro() -> mostrarMensagem(getString(R.string.msg_sessao_com_erro), Visual.ERRO)
            !Discos.todos(this) -> mostrarMensagem(getString(R.string.msg_importar))
            !Discos.extraidos(this) -> mostrarMensagem(getString(R.string.msg_primeira_extracao))
            else -> mostrarMensagem(getString(R.string.msg_pronto))
        }
    }

    /** O log da última sessão do jogo (depois da marca de início) tem crash do jogo ou da HotSpot? */
    private fun ultimaSessaoComErro(): Boolean {
        val cauda = Logs.cauda(this, 512 * 1024)
        val i = cauda.lastIndexOf(Abrir.MARCA_JOGO)
        if(i < 0) return false
        // Até o próximo "==== Preparando" (um teste aberto depois não conta como sessão do jogo)
        val fim = cauda.indexOf("==== Preparando ", i + Abrir.MARCA_JOGO.length).let { if(it < 0) cauda.length else it }
        val sessao = cauda.substring(i, fim)
        return listOf("Crash detected", "Falha ao iniciar", "ERRO ao preparar", "A fatal error has been detected").any { it in sessao }
    }

    // ---- Atualizações ----

    private fun nomeCanal(c: Atualizacao.Canal) = getString(if(c == Atualizacao.Canal.TESTE) R.string.canal_teste else R.string.canal_estavel)

    /** "Versão 0.8.0 · em dia" ou a versão nova, o canal, o botão Verificar/Atualizar e as novidades. */
    private fun mostrarAtualizacao(estado: String? = null, destaque: Boolean = false) {
        val instalada = Atualizacao.versaoInstalada(this)
        val canal = nomeCanal(Atualizacao.canal(this))
        val versao = getString(R.string.atualizacao_versao, instalada)
        val nova = disponivel
        val texto = estado ?: nova?.let { getString(R.string.atualizacao_disponivel, it.tag.removePrefix("v")) }
        estadoAtualizacao.text = if(texto != null) "$versao · $texto" else versao
        estadoAtualizacao.setTextColor(if(destaque || (estado == null && nova != null)) Visual.OURO else Visual.TEXTO)
        botaoCanal.text = getString(R.string.atualizacao_canal, canal)
        botaoAtualizar.text = getString(if(nova != null) R.string.atualizacao_atualizar else R.string.atualizacao_verificar)
        botaoAtualizar.isEnabled = !ocupado && !verificando
        botaoCanal.isEnabled = !ocupado && !verificando
        val corpo = nova?.notas?.let { limparNotas(it) }.orEmpty()
        notas.text = if(nova != null && corpo.isNotEmpty()) getString(R.string.atualizacao_novidades, nova.tag.removePrefix("v")) + "\n\n" + corpo else ""
        notas.visibility = if(notas.text.isEmpty()) View.GONE else View.VISIBLE
        itens[Secao.ATUALIZACOES]?.selo?.apply {
            text = if(nova != null) "●" else ""
            setTextColor(Visual.OURO)
        }
        resumoVersao.text = getString(R.string.resumo_versao_valor, instalada, canal) + (nova?.let { " · " + getString(R.string.atualizacao_disponivel, it.tag.removePrefix("v")) } ?: "")
        rodape.text = getString(R.string.rodape_versao, instalada, canal)
        atualizarDetalhe()
    }

    /** Notas do release em Markdown, em texto simples para a tela. */
    private fun limparNotas(md: String): String = md.lines()
        .map { it.trimEnd().replace(Regex("^#+\\s*"), "").replace(Regex("^\\s*[-*]\\s+"), "• ").replace("**", "").replace("`", "") }
        .joinToString("\n")
        .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private fun verificarAtualizacao() {
        if(verificando || ocupado) return
        verificando = true
        mostrarAtualizacao(getString(R.string.atualizacao_verificando))
        Thread {
            var estado: String? = null
            try {
                disponivel = Atualizacao.buscar(this)
                if(disponivel == null) estado = getString(R.string.atualizacao_em_dia)
            } catch(e: Exception) {
                Logs.escrever(this, "Atualização: não deu para verificar: $e")
                estado = getString(R.string.atualizacao_sem_conexao)
            } finally {
                verificando = false
                runOnUiThread { mostrarAtualizacao(estado) }
            }
        }.start()
    }

    private fun trocarCanal() {
        val novo = if(Atualizacao.canal(this) == Atualizacao.Canal.ESTAVEL) Atualizacao.Canal.TESTE else Atualizacao.Canal.ESTAVEL
        Atualizacao.definirCanal(this, novo)
        disponivel = null
        verificarAtualizacao()
    }

    private fun acaoAtualizacao() {
        val nova = disponivel
        if(nova == null) {
            verificarAtualizacao()
            return
        }
        if(ocupado) return
        // O Android só deixa um app instalar atualizações depois que a pessoa permite ("instalar apps desconhecidos")
        if(!Atualizacao.podeInstalar(this)) {
            mostrarAtualizacao(getString(R.string.atualizacao_permitir), destaque = true)
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        definirOcupado(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val rotulo = nova.tag.removePrefix("v")
        Thread {
            try {
                Atualizacao.baixarEInstalar(this, nova, object : Atualizacao.Andamento {
                    override fun baixando(copiados: Long, total: Long) = runOnUiThread {
                        val pct = if(total > 0) (copiados * 100 / total).toInt() else 0
                        mostrarAtualizacao(getString(R.string.atualizacao_baixando, rotulo, pct), destaque = true)
                    }

                    override fun aguardandoConfirmacao() = runOnUiThread {
                        mostrarAtualizacao(getString(R.string.atualizacao_confirmar), destaque = true)
                    }
                })
            } catch(e: Exception) {
                Logs.escrever(this, "Atualização falhou: ${e.stackTraceToString()}")
                runOnUiThread { mostrarAtualizacao(getString(R.string.atualizacao_falhou, e.message ?: e.toString())) }
            } finally {
                runOnUiThread {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    definirOcupado(false)
                }
            }
        }.start()
    }

    /** Resultado do PackageInstaller (PendingIntent da sessão): pedir a confirmação da pessoa ou mostrar a falha. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if(intent.action != Atualizacao.ACAO_RESULTADO) return
        when(val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmar = if(Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmar?.let { startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> mostrarAtualizacao(getString(R.string.atualizacao_instalada), destaque = true)
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                Logs.escrever(this, "Atualização recusada pelo instalador: $msg")
                mostrarAtualizacao(getString(R.string.atualizacao_falhou, msg))
            }
        }
    }

    // ---- Ações ----

    private fun jogar() {
        if(ocupado) return
        if(!Discos.todos(this)) {
            mostrar(Secao.DISCOS)
            mostrarMensagem(getString(R.string.msg_importar), Visual.TEXTO)
            return
        }
        definirOcupado(true)
        Abrir.jvm(this, "Jogo", TelaActivity::class.java, Jvm.CLASSE_DO_JOGO, { mostrarMensagem(it, Visual.TEXTO) }) { definirOcupado(false) }
    }

    /** Disco faltando: seletor direto. Disco importado: trocar ou apagar a cópia. */
    private fun acoesDoDisco(indice: Int) {
        if(ocupado) return
        if(!Discos.arquivo(this, indice).isFile) {
            Discos.pedirUm(this, indice)
            return
        }
        val n = indice + 1
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.disco_n, n))
            .setItems(arrayOf(getString(R.string.disco_trocar, n), getString(R.string.disco_apagar, n))) { _, qual ->
                if(qual == 0) Discos.pedirUm(this, indice) else confirmarApagarDisco(indice)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmarApagarDisco(indice: Int) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.disco_apagar_confirmar, indice + 1))
            .setPositiveButton(getString(R.string.disco_apagar, indice + 1)) { _, _ ->
                if(ocupado) return@setPositiveButton
                Discos.apagar(this, indice)
                atualizarDiscos()
                mostrarMensagem(getString(R.string.msg_disco_apagado, indice + 1), Visual.TEXTO)
                linhas[indice].requestFocus()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** "1", "1 e 2", "1, 2 e 3" */
    private fun listaDeDiscos(indices: Collection<Int>): String {
        val nums = indices.sorted().map { (it + 1).toString() }
        if(nums.size <= 1) return nums.joinToString("")
        return nums.dropLast(1).joinToString(", ") + " " + getString(R.string.conjuncao_e) + " " + nums.last()
    }

    /**
     * Importar: confere os arquivos (só o começo de cada um), pergunta antes de substituir disco já importado e copia.
     * [esperado]: troca de um disco só (escolhida na linha do disco), que já vale como confirmação.
     */
    private fun importarDiscos(uris: List<Uri>, esperado: Int? = null) {
        if(ocupado) return
        definirOcupado(true)
        // A cópia de ~700 MB por disco leva alguns segundos: tela acesa até terminar
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Thread {
            try {
                val conferidos = Discos.conferir(this, uris, object : Discos.Andamento {
                    override fun conferindo(nome: String) = runOnUiThread { mostrarMensagem(getString(R.string.msg_conferindo, nome), Visual.TEXTO) }
                })
                val lista = if(esperado == null) conferidos else conferidos.map {
                    val i = it.indice
                    if(i != null && i != esperado) Discos.Escolhido(it.uri, it.nome, it.tamanho, null, getString(R.string.recusa_outro_numero, i + 1, esperado + 1)) else it
                }
                val existentes = lista.mapNotNull { it.indice }.filter { Discos.arquivo(this, it).isFile }.toSortedSet()
                when {
                    esperado != null -> copiarDiscos(lista, setOf(esperado))
                    existentes.isEmpty() -> copiarDiscos(lista, emptySet())
                    else -> runOnUiThread { perguntarSubstituir(lista, existentes) }
                }
            } catch(e: Throwable) {
                Logs.escrever(this, "ERRO ao conferir discos: ${e.stackTraceToString()}")
                runOnUiThread {
                    terminarImportacao()
                    mostrarMensagem(getString(R.string.msg_erro_inesperado, (e.message ?: e).toString()), Visual.ERRO)
                }
            }
        }.start()
    }

    private fun perguntarSubstituir(lista: List<Discos.Escolhido>, existentes: Set<Int>) {
        var respondido = false
        fun seguir(substituir: Set<Int>) {
            if(respondido) return
            respondido = true
            Thread { copiarDiscos(lista, substituir) }.start()
        }
        val pergunta = getString(if(existentes.size == 1) R.string.substituir_um else R.string.substituir_varios, listaDeDiscos(existentes))
        AlertDialog.Builder(this)
            .setMessage(pergunta + "\n\n" + getString(R.string.substituir_extracao))
            .setPositiveButton(R.string.substituir_sim) { _, _ -> seguir(existentes) }
            .setNegativeButton(R.string.substituir_nao) { _, _ -> seguir(emptySet()) }
            .setOnCancelListener { seguir(emptySet()) }
            .show()
    }

    /** Copia (na thread de quem chama, fora da principal) e mostra o resultado. */
    private fun copiarDiscos(lista: List<Discos.Escolhido>, substituir: Set<Int>) {
        val recusas = mutableListOf<String>()
        var novos = 0
        val extraidoAntes = Discos.extraidos(this)
        try {
            Discos.copiar(this, lista, substituir, object : Discos.Andamento {
                override fun copiando(indice: Int, copiados: Long, total: Long) = runOnUiThread {
                    linhas[indice].copiando(copiados, total)
                    mostrarMensagem(getString(R.string.msg_copiando_disco, indice + 1), Visual.TEXTO)
                }

                override fun importado(indice: Int, novo: Boolean) {
                    if(novo) novos++
                    runOnUiThread { linhas[indice].mostrar(Discos.tamanho(this@MainActivity, indice), Discos.origem(this@MainActivity, indice)) }
                }

                override fun recusado(nome: String, motivo: String) {
                    recusas += "$nome: $motivo"
                }
            })
        } catch(e: Throwable) {
            Logs.escrever(this, "ERRO ao importar discos: ${e.stackTraceToString()}")
            recusas += getString(R.string.msg_erro_inesperado, (e.message ?: e).toString())
        } finally {
            runOnUiThread {
                terminarImportacao()
                val partes = mutableListOf<String>()
                if(novos > 0) partes += resources.getQuantityString(R.plurals.msg_discos_importados, novos, novos)
                partes += recusas
                if(extraidoAntes && !Discos.extraidos(this)) partes += getString(R.string.msg_reextrair)
                else if(novos > 0 && Discos.todos(this)) partes += getString(R.string.msg_todos_prontos)
                mostrarMensagem(partes.joinToString("\n").ifEmpty { getString(R.string.msg_nenhum_novo) }, if(recusas.isEmpty()) Visual.TEXTO else Visual.ERRO)
            }
        }
    }

    private fun terminarImportacao() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        definirOcupado(false)
    }

    private fun importarMods(uris: List<Uri>) {
        if(ocupado) return
        definirOcupado(true)
        // O pacote HD tem 17 GB: alguns minutos com a tela acesa
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Thread {
            var resultado: Mods.Resultado? = null
            var erro: String? = null
            try {
                resultado = Mods.importar(this, uris, object : Mods.Andamento {
                    override fun copiando(nome: String, copiados: Long, total: Long) = runOnUiThread {
                        val pct = if(total > 0) (copiados * 100 / total).toInt() else 0
                        mostrarMensagem(getString(R.string.msg_importando_mods, nome, pct, gb(copiados)), Visual.TEXTO)
                    }
                })
            } catch(e: Throwable) {
                Logs.escrever(this, "ERRO ao importar mods: ${e.stackTraceToString()}")
                erro = getString(R.string.msg_erro_inesperado, (e.message ?: e).toString())
            } finally {
                runOnUiThread {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    definirOcupado(false)
                    atualizarMods()
                    val r = resultado
                    val partes = mutableListOf<String>()
                    if(r != null) {
                        if(r.mods > 0 || r.arquivos > 0) partes += getString(R.string.msg_mods_importados, r.mods, r.arquivos)
                        if(r.incompativeis.isNotEmpty()) partes += getString(R.string.msg_mods_incompativeis, r.incompativeis.joinToString(", "))
                        partes += r.recusas
                        if(r.mods > 0) partes += getString(R.string.msg_mods_ativar)
                    }
                    erro?.let { partes += it }
                    val falhou = erro != null || r == null || r.recusas.isNotEmpty()
                    mostrarMensagem(partes.joinToString("\n"), if(falhou) Visual.ERRO else Visual.TEXTO)
                }
            }
        }.start()
    }

    private fun confirmarRemoverMods() {
        if(ocupado) return
        val total = situacaoMods?.total ?: Mods.tamanho(this)
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.mods_remover_confirmar, gb(total)))
            .setPositiveButton(R.string.remover_mods) { _, _ ->
                definirOcupado(true)
                Thread {
                    Mods.remover(this)
                    runOnUiThread {
                        definirOcupado(false)
                        atualizarMods()
                        mostrarMensagem(getString(R.string.msg_mods_removidos), Visual.TEXTO)
                    }
                }.start()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @Deprecated("API de Activity sem AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        SalvarLog.resultado(this, requestCode, resultCode, data)
        val discos = Discos.escolhidos(requestCode, resultCode, data)
        if(discos.isNotEmpty()) importarDiscos(discos)
        Discos.escolhidoUm(requestCode, resultCode, data)?.let { (indice, uri) -> importarDiscos(listOf(uri), indice) }
        val mods = Mods.escolhidos(requestCode, resultCode, data)
        if(mods.isNotEmpty()) importarMods(mods)
    }
}

/** Item do menu da esquerda: nome e um selo à direita (ex.: "4/4", número de mods, ● de versão nova). */
private class ItemMenu(ctx: Context, rotulo: String, principal: Boolean) : LinearLayout(ctx) {
    val selo: TextView = Visual.texto(ctx, "", 13.5f, Visual.TEXTO_SECUNDARIO)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        background = Visual.fundoItem(ctx)
        val d = { v: Float -> Visual.dp(ctx, v) }
        setPadding(d(16f), d(if(principal) 11f else 8f), d(14f), d(if(principal) 11f else 8f))
        addView(Visual.texto(ctx, rotulo, if(principal) 20f else 16.5f, if(principal) Visual.OURO else Visual.TEXTO, Visual.SERIFA_NEGRITO).apply {
            letterSpacing = if(principal) 0.08f else 0.02f
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(selo)
    }
}

/**
 * Uma linha da janela de discos, selecionável: orbe (aceso = importado), nome, código, estado ou progresso da
 * cópia e o nome do arquivo de origem (para saber se é o original ou o traduzido).
 */
private class LinhaDisco(ctx: Context, val indice: Int) : LinearLayout(ctx) {
    private val orbe = ImageView(ctx).apply { setImageResource(R.drawable.orbe) }
    private val estado = Visual.texto(ctx, "", 13.5f).apply { gravity = Gravity.END }
    private val origem = Visual.texto(ctx, "", 12f, Visual.TEXTO_SECUNDARIO).apply {
        gravity = Gravity.END
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.MIDDLE
    }
    private val barra = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        progressTintList = ColorStateList.valueOf(Visual.OURO)
        progressBackgroundTintList = ColorStateList.valueOf(0x40FFFFFF)
        visibility = View.GONE
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        background = Visual.fundoItem(ctx)
        val d = { v: Float -> Visual.dp(ctx, v) }
        setPadding(d(10f), d(6f), d(12f), d(6f))
        addView(orbe, LayoutParams(d(30f), d(30f)).apply { marginEnd = d(14f) })
        addView(LinearLayout(ctx).apply {
            orientation = VERTICAL
            addView(Visual.texto(ctx, ctx.getString(R.string.disco_n, indice + 1), 16.5f, Visual.TEXTO, Visual.SERIFA_NEGRITO))
            addView(Visual.texto(ctx, Discos.codigo(indice), 12f, Visual.TEXTO_SECUNDARIO))
        })
        addView(LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.END
            addView(estado, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(origem, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(barra, LayoutParams(LayoutParams.MATCH_PARENT, d(4f)).apply { topMargin = d(5f) })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = d(16f) })
    }

    /** [tamanho] em bytes, ou negativo se o disco não foi importado; [arquivo] = nome do arquivo de origem. */
    fun mostrar(tamanho: Long, arquivo: String?) {
        barra.visibility = View.GONE
        if(tamanho >= 0) {
            orbe.clearColorFilter()
            orbe.alpha = 1f
            estado.text = context.getString(R.string.disco_pronto, tamanho shr 20)
            estado.setTextColor(Visual.OURO)
            origem.text = arquivo.orEmpty()
        } else {
            orbe.colorFilter = Visual.APAGADO
            orbe.alpha = 0.3f
            estado.text = context.getString(R.string.disco_faltando)
            estado.setTextColor(Visual.TEXTO_SECUNDARIO)
            origem.text = ""
        }
        origem.visibility = if(origem.text.isEmpty()) View.GONE else View.VISIBLE
    }

    fun copiando(copiados: Long, total: Long) {
        orbe.clearColorFilter()
        orbe.alpha = 0.65f
        barra.visibility = View.VISIBLE
        barra.isIndeterminate = total <= 0
        if(total > 0) barra.progress = (copiados * 1000 / total).toInt()
        estado.text = if(total > 0) {
            context.getString(R.string.disco_copiando_de, copiados shr 20, total shr 20)
        } else {
            context.getString(R.string.disco_copiando, copiados shr 20)
        }
        estado.setTextColor(Visual.TEXTO)
    }
}
