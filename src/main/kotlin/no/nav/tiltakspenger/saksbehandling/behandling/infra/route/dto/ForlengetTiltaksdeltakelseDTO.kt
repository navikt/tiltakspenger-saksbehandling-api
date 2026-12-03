package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengedeTiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengetTiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/** En tiltaksdeltakelse saksbehandler har valgt å forlenge vedtaket for, og dagen den forlenges til og med. */
data class ForlengetTiltaksdeltakelseDTO(
    val internDeltakelseId: String,
    val tilOgMed: LocalDate,
)

fun List<ForlengetTiltaksdeltakelseDTO>.tilForlengedeTiltaksdeltakelser(): ForlengedeTiltaksdeltakelser {
    val tiltaksdeltakelser = requireNotNull(this.toNonEmptyListOrNull()) { "Må forlenge for minst én tiltaksdeltakelse" }
    return ForlengedeTiltaksdeltakelser(
        tiltaksdeltakelser.map {
            ForlengetTiltaksdeltakelse(
                tiltaksdeltakerId = TiltaksdeltakerId.fromString(it.internDeltakelseId),
                tilOgMed = it.tilOgMed,
            )
        },
    )
}
