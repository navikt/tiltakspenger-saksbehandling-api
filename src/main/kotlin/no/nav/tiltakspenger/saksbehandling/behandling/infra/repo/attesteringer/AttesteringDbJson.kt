package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.attesteringer

import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.AttesteringId.Companion.fromString
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringsstatus
import java.time.LocalDateTime

data class AttesteringDbJson(
    val id: String,
    val status: String,
    val meldingTilBeslutter: String?,
    val meldingTilSaksbehandler: String?,
    val utførtAv: String,
    val tidspunkt: LocalDateTime,
) {
    fun toDomain(): Attestering =
        when (status.toAttesteringsstatus()) {
            Attesteringsstatus.SENDT_TIL_BESLUTNING -> Attestering.SendtTilBeslutning(
                id = fromString(id),
                meldingTilBeslutter = meldingTilBeslutter?.toNonBlankString(),
                utførtAv = utførtAv,
                tidspunkt = tidspunkt,
            )

            Attesteringsstatus.SENDT_TILBAKE -> Attestering.SendtTilbake(
                id = fromString(id),
                meldingTilSaksbehandler = meldingTilSaksbehandler?.toNonBlankString(),
                utførtAv = utførtAv,
                tidspunkt = tidspunkt,
            )

            Attesteringsstatus.GODKJENT -> Attestering.Godkjent(
                id = fromString(id),
                meldingTilSaksbehandler = meldingTilSaksbehandler?.toNonBlankString(),
                utførtAv = utførtAv,
                tidspunkt = tidspunkt,
            )
        }
}

fun Attestering.toDbJson(): AttesteringDbJson =
    AttesteringDbJson(
        id = id.toString(),
        status = status.toDbJson(),
        meldingTilBeslutter = (this as? Attestering.SendtTilBeslutning)?.meldingTilBeslutter?.value,
        meldingTilSaksbehandler = when (this) {
            is Attestering.SendtTilBeslutning -> null
            is Attestering.SendtTilbake -> meldingTilSaksbehandler?.value
            is Attestering.Godkjent -> meldingTilSaksbehandler?.value
        },
        utførtAv = utførtAv,
        tidspunkt = tidspunkt,
    )
