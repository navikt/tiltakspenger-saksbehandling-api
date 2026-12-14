package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.attesteringer

import no.nav.tiltakspenger.saksbehandling.felles.Attesteringsstatus

enum class AttesteringsstatusDbJson {
    GODKJENT,
    SENDT_TILBAKE,
    SENDT_TIL_BESLUTNING,
}

fun String.toAttesteringsstatus(): Attesteringsstatus =
    when (AttesteringsstatusDbJson.valueOf(this)) {
        AttesteringsstatusDbJson.GODKJENT -> Attesteringsstatus.GODKJENT
        AttesteringsstatusDbJson.SENDT_TILBAKE -> Attesteringsstatus.SENDT_TILBAKE
        AttesteringsstatusDbJson.SENDT_TIL_BESLUTNING -> Attesteringsstatus.SENDT_TIL_BESLUTNING
    }

fun Attesteringsstatus.toDbJson(): String =
    when (this) {
        Attesteringsstatus.GODKJENT -> AttesteringsstatusDbJson.GODKJENT
        Attesteringsstatus.SENDT_TILBAKE -> AttesteringsstatusDbJson.SENDT_TILBAKE
        Attesteringsstatus.SENDT_TIL_BESLUTNING -> AttesteringsstatusDbJson.SENDT_TIL_BESLUTNING
    }.toString()
