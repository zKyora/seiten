package dev.kyora.seiten.obra

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import dev.kyora.seiten.ui.ChaveFolha
import dev.kyora.seiten.ui.Folha
import dev.kyora.seiten.ui.LinhaFolha
import dev.kyora.seiten.ui.SecaoFolha
import dev.kyora.seiten.ui.TextoFolha
import eu.kanade.domain.manga.model.downloadedFilter
import eu.kanade.presentation.manga.DownloadAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.ArrowDownward
import mihon.icons.materialsymbols.rounded.ArrowUpward
import mihon.icons.materialsymbols.rounded.Bookmark
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.EditNote
import mihon.icons.materialsymbols.rounded.Folder
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.Share
import mihon.icons.materialsymbols.rounded.SwapCalls
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.manga.model.Manga

/** Conta quantos capítulos cada versão (scanlator) tem. Pura, para teste. */
fun contarVersoes(scanlators: List<String?>, disponiveis: Set<String>): List<Pair<String, Int>> {
    val contagem = scanlators.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.groupingBy { it }.eachCount()
    return disponiveis.map { it to (contagem[it] ?: 0) }.sortedByDescending { it.second }
}

/** Esconde ou mostra uma versão, sem nunca esconder todas. */
fun trocarVersao(excluidas: Set<String>, disponiveis: Set<String>, nome: String, mostrar: Boolean): Set<String> {
    val novas = if (mostrar) excluidas - nome else excluidas + nome
    return if (disponiveis.isNotEmpty() && disponiveis.all { it in novas }) excluidas else novas
}

/**
 * Torii: folha "Capítulos" do Seiten antigo — mostrar só não lidos/baixados/favoritos, as versões da tradução
 * (official, unofficial…) com chave para esconder as que você não lê, e a ordem da lista.
 */
@Composable
fun FolhaCapitulos(
    manga: Manga,
    disponiveis: Set<String>,
    excluidas: Set<String>,
    aoMudarNaoLidos: (TriState) -> Unit,
    aoMudarBaixados: (TriState) -> Unit,
    aoMudarFavoritos: (TriState) -> Unit,
    aoMudarOrdem: (Long) -> Unit,
    aoMudarVersoes: (Set<String>) -> Unit,
    aoFechar: () -> Unit,
) {
    val context = LocalContext.current
    val soBaixados = context.appGraph.basePreferences.downloadedOnly.get()
    val versoes by produceState(disponiveis.map { it to 0 }, manga.id, disponiveis) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                contarVersoes(context.appGraph.getChaptersByMangaId.await(manga.id).map { it.scanlator }, disponiveis)
            }.getOrDefault(disponiveis.map { it to 0 })
        }
    }

    Folha(titulo = "Capítulos", aoFechar = aoFechar) {
        SecaoFolha("Mostrar só")
        ChaveFolha(
            texto = "Não lidos",
            ligado = manga.unreadFilter == TriState.ENABLED_IS,
            aoMudar = { aoMudarNaoLidos(if (it) TriState.ENABLED_IS else TriState.DISABLED) },
        )
        if (!soBaixados) {
            ChaveFolha(
                texto = "Baixados",
                ligado = manga.downloadedFilter == TriState.ENABLED_IS,
                aoMudar = { aoMudarBaixados(if (it) TriState.ENABLED_IS else TriState.DISABLED) },
            )
        }
        ChaveFolha(
            texto = "Favoritos",
            ligado = manga.bookmarkedFilter == TriState.ENABLED_IS,
            aoMudar = { aoMudarFavoritos(if (it) TriState.ENABLED_IS else TriState.DISABLED) },
        )

        if (disponiveis.size > 1) {
            SecaoFolha("Versões (tradução)")
            TextoFolha(
                "Esta obra tem o mesmo capítulo em mais de uma versão. Desligue as que não quer ver: " +
                    "elas saem da lista e o leitor pula direto para a próxima da versão que você lê.",
            )
            versoes.forEach { (nome, total) ->
                ChaveFolha(
                    texto = nome,
                    detalhe = when {
                        total <= 0 -> null
                        total == 1 -> "1 capítulo"
                        else -> "$total capítulos"
                    },
                    ligado = nome !in excluidas,
                    aoMudar = { mostrar -> aoMudarVersoes(trocarVersao(excluidas, disponiveis, nome, mostrar)) },
                )
            }
        }

        SecaoFolha("Ordem")
        val novosPrimeiro = manga.sortDescending()
        LinhaFolha(
            texto = "Mais novos primeiro",
            icone = MaterialSymbols.Rounded.ArrowDownward,
            marcado = novosPrimeiro,
            onClick = { if (!novosPrimeiro) aoMudarOrdem(manga.sorting) },
        )
        LinhaFolha(
            texto = "Mais antigos primeiro",
            icone = MaterialSymbols.Rounded.ArrowUpward,
            marcado = !novosPrimeiro,
            onClick = { if (novosPrimeiro) aoMudarOrdem(manga.sorting) },
        )
    }
}

/** Torii: folha "Baixar para ler offline", no lugar do menu suspenso do Mihon. */
@Composable
fun FolhaBaixar(aoEscolher: (DownloadAction) -> Unit, aoFechar: () -> Unit) {
    Folha(titulo = "Baixar para ler offline", aoFechar = aoFechar) {
        val escolher = { acao: DownloadAction -> aoEscolher(acao); aoFechar() }
        LinhaFolha("Próximo capítulo", { escolher(DownloadAction.NEXT_1_CHAPTER) }, MaterialSymbols.Rounded.Download)
        LinhaFolha("Próximos 5", { escolher(DownloadAction.NEXT_5_CHAPTERS) }, MaterialSymbols.Rounded.Download)
        LinhaFolha("Próximos 10", { escolher(DownloadAction.NEXT_10_CHAPTERS) }, MaterialSymbols.Rounded.Download)
        LinhaFolha("Próximos 25", { escolher(DownloadAction.NEXT_25_CHAPTERS) }, MaterialSymbols.Rounded.Download)
        LinhaFolha("Todos os não lidos", { escolher(DownloadAction.UNREAD_CHAPTERS) }, MaterialSymbols.Rounded.Download)
        LinhaFolha("Favoritos", { escolher(DownloadAction.BOOKMARKED_CHAPTERS) }, MaterialSymbols.Rounded.Bookmark)
    }
}

/** Torii: folha com as outras ações da obra, no lugar dos três pontinhos do Mihon. */
@Composable
fun FolhaOpcoesObra(
    aoAtualizar: () -> Unit,
    aoCategorias: (() -> Unit)?,
    aoMigrar: (() -> Unit)?,
    aoCompartilhar: (() -> Unit)?,
    aoAnotacoes: () -> Unit,
    aoFechar: () -> Unit,
) {
    Folha(titulo = "Opções da obra", aoFechar = aoFechar) {
        val e = { acao: () -> Unit -> { acao(); aoFechar() } }
        LinhaFolha("Atualizar capítulos e informações", e(aoAtualizar), MaterialSymbols.Rounded.Refresh)
        aoMigrar?.let { LinhaFolha("Migrar para outra fonte", e(it), MaterialSymbols.Rounded.SwapCalls) }
        aoCategorias?.let { LinhaFolha("Categorias", e(it), MaterialSymbols.Rounded.Folder) }
        LinhaFolha("Anotações", e(aoAnotacoes), MaterialSymbols.Rounded.EditNote)
        aoCompartilhar?.let { LinhaFolha("Compartilhar", e(it), MaterialSymbols.Rounded.Share) }
    }
}
