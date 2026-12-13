package eu.kanade.tachiyomi.data.backup

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenDia
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenEvento
import eu.kanade.tachiyomi.data.backup.models.BackupSeitenObra
import tachiyomi.data.seiten.SeitenRepository

/**
 * Seiten: põe no backup, e tira dele, os dados que o Mihon não tem (status, nota, tags, estatísticas por dia).
 */
@Inject
class SeitenBackup(
    private val repository: SeitenRepository,
) {

    suspend fun obras(): List<BackupSeitenObra> = repository.obras().map {
        BackupSeitenObra(
            source = it.source,
            url = it.url,
            status = it.status,
            nota = it.nota,
            tags = it.tags,
            concluidaEm = it.concluidaEm,
        )
    }

    suspend fun dias(): List<BackupSeitenDia> = repository.dias().map {
        BackupSeitenDia(dia = it.dia, segundos = it.segundos, capitulos = it.capitulos)
    }

    suspend fun eventos(): List<BackupSeitenEvento> = repository.eventos().map {
        BackupSeitenEvento(dia = it.dia, generos = it.generos, source = it.source, url = it.url)
    }

    suspend fun restaurar(
        obras: List<BackupSeitenObra>,
        dias: List<BackupSeitenDia>,
        eventos: List<BackupSeitenEvento>,
    ): Int {
        return repository.restaurar(
            obras = obras.map {
                SeitenRepository.Obra(it.source, it.url, it.status, it.nota, it.tags, it.concluidaEm, it.anotacao)
            },
            dias = dias.map { SeitenRepository.Dia(it.dia, it.segundos, it.capitulos) },
            eventos = eventos.map { SeitenRepository.Evento(it.dia, it.generos, it.source, it.url) },
        )
    }
}
