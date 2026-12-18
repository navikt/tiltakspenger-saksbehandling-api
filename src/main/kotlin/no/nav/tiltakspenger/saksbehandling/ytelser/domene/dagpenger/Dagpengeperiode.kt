package no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger

import no.nav.tiltakspenger.libs.periode.Overlapp
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.ÅpenPeriode
import java.time.LocalDate

/**
 * En rettighetsperiode for dagpenger, slik dp-datadeling rapporterer den.
 *
 * @param tilOgMed null betyr at rettigheten fortsatt er løpende.
 * @param ytelsetype null når kilden ikke oppgir ytelsetypen, slik sakene fra dp-datadeling ikke gjør.
 * @param harRett false betyr at perioden er en pause uten rett til dagpenger.
 * Perioder lagret før vi fikk med pauser, har alltid rett.
 */
data class Dagpengeperiode(
    val fraOgMed: LocalDate,
    val tilOgMed: LocalDate?,
    val ytelsetype: Ytelsetype?,
    val kilde: Kilde,
    val harRett: Boolean,
) {
    /**
     * En periode uten sluttdato kan overlappe med alt etter at den startet, og gir [Overlapp.Kanskje].
     * Se [ÅpenPeriode.overlapperMed].
     */
    fun overlapperMed(periode: Periode): Overlapp = ÅpenPeriode(fraOgMed, tilOgMed).overlapperMed(periode)

    enum class Ytelsetype {
        ORDINÆRE_DAGPENGER,
        PERMITTERING,
        PERMITTERING_FISKEINDUSTRI,
    }

    enum class Kilde {
        ARENA,
        DP_SAK,
    }
}
