package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Seiten: o que o app guarda de cada obra além do Mihon. A obra é achada pela fonte e pelo endereço,
 * porque o número interno muda de um aparelho para outro.
 */
@Serializable
class BackupSeitenObra(
    @ProtoNumber(1) var source: Long,
    @ProtoNumber(2) var url: String,
    @ProtoNumber(3) var status: String? = null,
    @ProtoNumber(4) var nota: Int? = null,
    @ProtoNumber(5) var tags: List<String> = emptyList(),
    @ProtoNumber(6) var concluidaEm: String? = null,
    // Só vem da importação do Seiten antigo; no app novo a anotação fica nas notas da obra do Mihon.
    @ProtoNumber(7) var anotacao: String? = null,
)

/** Tempo de leitura e capítulos lidos num dia (dia no formato 2026-12-13). */
@Serializable
class BackupSeitenDia(
    @ProtoNumber(1) var dia: String,
    @ProtoNumber(2) var segundos: Long = 0,
    @ProtoNumber(3) var capitulos: Long = 0,
)

/** Um capítulo lido, com os gêneros da obra naquele momento (para as estatísticas do ano). */
@Serializable
class BackupSeitenEvento(
    @ProtoNumber(1) var dia: String,
    @ProtoNumber(2) var generos: List<String> = emptyList(),
    @ProtoNumber(3) var source: Long? = null,
    @ProtoNumber(4) var url: String? = null,
)
