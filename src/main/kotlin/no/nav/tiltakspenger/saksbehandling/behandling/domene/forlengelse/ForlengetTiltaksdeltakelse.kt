package no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse

import arrow.core.NonEmptyList
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/**
 * En tiltaksdeltakelse saksbehandler har valgt å forlenge vedtaket for, og dagen den forlenges til og med.
 * Alle tiltaksdeltakelsene i en forlengelse forlenges fra samme dag, se [ForlengerRammevedtak.forlengesFraOgMed].
 */
data class ForlengetTiltaksdeltakelse(
    val tiltaksdeltakerId: TiltaksdeltakerId,
    val tilOgMed: LocalDate,
)

/**
 * Tiltaksdeltakelsene en forlengelse gjelder for.
 * Hver tiltaksdeltakelse kan bare forlenges én gang.
 */
data class ForlengedeTiltaksdeltakelser(
    val verdier: NonEmptyList<ForlengetTiltaksdeltakelse>,
) {
    init {
        require(verdier.map { it.tiltaksdeltakerId }.distinct().size == verdier.size) {
            "En forlengelse kan ikke ha samme tiltaksdeltakelse flere ganger: ${verdier.map { it.tiltaksdeltakerId }}"
        }
    }

    /** Forlengelsen varer til og med den siste dagen noen av tiltaksdeltakelsene forlenges til. */
    val tilOgMed: LocalDate = verdier.maxOf { it.tilOgMed }

    val tiltaksdeltakerIder: NonEmptyList<TiltaksdeltakerId> = verdier.map { it.tiltaksdeltakerId }
}
