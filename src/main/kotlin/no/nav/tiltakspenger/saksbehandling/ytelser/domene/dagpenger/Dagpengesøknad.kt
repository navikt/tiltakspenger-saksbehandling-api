package no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger

import java.time.LocalDateTime
import java.util.UUID

/**
 * En søknad om dagpenger i ny dagpengeløsning (dp-sak), slik dp-datadeling rapporterer den.
 * Søknader i Arena er ikke med.
 *
 * @param innsendt tidspunktet søknaden ble sendt inn.
 * @param utfall hva behandlingen av søknaden førte til, f.eks. «Innvilgelse» eller «Avslag».
 * Er bare satt når [tilstand] er [Tilstand.FERDIG], og videreformidles slik dp-datadeling sender den.
 */
data class Dagpengesøknad(
    val søknadId: UUID,
    val innsendt: LocalDateTime,
    val tilstand: Tilstand,
    val utfall: String?,
) {
    enum class Tilstand {
        INNSENDT,
        UNDER_BEHANDLING,
        FERDIG,
        AVBRUTT,
    }
}
