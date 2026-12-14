package no.nav.tiltakspenger.saksbehandling.infra.route

import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import java.time.LocalDateTime

data class AttesteringDTO(
    val id: String,
    val type: AttesteringstypeDTO,
    val utførtAv: String,
    val tidspunkt: LocalDateTime,
    val tekst: SladdbarVerdi<String?>,
)

enum class AttesteringstypeDTO {
    SENDT_TIL_BESLUTNING,
    SENDT_TILBAKE,
    GODKJENT,
}

fun Attesteringer.toAttesteringDTO(): List<AttesteringDTO> = this.map { it.toDTO() }

private fun Attestering.toDTO(): AttesteringDTO = when (this) {
    is Attestering.SendtTilBeslutning -> AttesteringDTO(
        id = id.toString(),
        type = AttesteringstypeDTO.SENDT_TIL_BESLUTNING,
        utførtAv = utførtAv,
        tidspunkt = tidspunkt,
        tekst = meldingTilBeslutter?.value.ikkeSladdet(),
    )

    is Attestering.SendtTilbake -> AttesteringDTO(
        id = id.toString(),
        type = AttesteringstypeDTO.SENDT_TILBAKE,
        utførtAv = utførtAv,
        tidspunkt = tidspunkt,
        tekst = meldingTilSaksbehandler?.value.ikkeSladdet(),
    )

    is Attestering.Godkjent -> AttesteringDTO(
        id = id.toString(),
        type = AttesteringstypeDTO.GODKJENT,
        utførtAv = utførtAv,
        tidspunkt = tidspunkt,
        tekst = meldingTilSaksbehandler?.value.ikkeSladdet(),
    )
}
