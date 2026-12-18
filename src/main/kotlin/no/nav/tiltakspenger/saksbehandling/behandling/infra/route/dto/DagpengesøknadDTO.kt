package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import java.time.LocalDateTime

/**
 * @param utfall er bare satt når [tilstand] er [TilstandDTO.FERDIG].
 */
data class DagpengesøknadDTO(
    val søknadId: String,
    val innsendt: LocalDateTime,
    val tilstand: TilstandDTO,
    val utfall: String?,
) {
    enum class TilstandDTO {
        INNSENDT,
        UNDER_BEHANDLING,
        FERDIG,
        AVBRUTT,
    }
}

fun Dagpengesøknad.toDto(): DagpengesøknadDTO = DagpengesøknadDTO(
    søknadId = this.søknadId.toString(),
    innsendt = this.innsendt,
    tilstand = when (this.tilstand) {
        Dagpengesøknad.Tilstand.INNSENDT -> DagpengesøknadDTO.TilstandDTO.INNSENDT
        Dagpengesøknad.Tilstand.UNDER_BEHANDLING -> DagpengesøknadDTO.TilstandDTO.UNDER_BEHANDLING
        Dagpengesøknad.Tilstand.FERDIG -> DagpengesøknadDTO.TilstandDTO.FERDIG
        Dagpengesøknad.Tilstand.AVBRUTT -> DagpengesøknadDTO.TilstandDTO.AVBRUTT
    },
    utfall = this.utfall,
)
