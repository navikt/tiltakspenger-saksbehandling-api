package no.nav.tiltakspenger.saksbehandling.ytelser.domene

import no.nav.tiltakspenger.libs.periode.Periode

/**
 * En ytelse hentet fra en ekstern ytelseskilde, se [Ytelsetype] for hvilke kilder som brukes.
 * [kildetekst] er ytelsestypen slik kilden sendte den, så saksbehandlere kan sammenligne med andre flater som viser ytelser og utbetalinger.
 */
sealed interface Ytelse {
    val kildetekst: String?
    val perioder: List<Periode>

    fun overlapperMed(periode: Periode): Boolean = perioder.any { it.overlapperMed(periode) }

    data class Kjent(
        val ytelsetype: Ytelsetype,
        override val kildetekst: String,
        override val perioder: List<Periode>,
    ) : Ytelse

    /**
     * En ytelse med en ytelsestype vi ikke kjenner.
     * [kildetekst] er null kun når sokos-utbetaldata ikke sendte noen ytelsestype.
     * Spec-en til sokos-utbetaldata tillater det, men ingen behandling i prod hadde en slik ytelse før 2026-11-04.
     * For ung-sak er ytelseskoden påkrevd, så [kildetekst] er alltid satt for ukjente ytelser derfra.
     */
    data class Ukjent(
        override val kildetekst: String?,
        override val perioder: List<Periode>,
    ) : Ytelse
}
