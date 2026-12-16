package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import arrow.core.Nel
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import java.time.LocalDateTime

sealed interface Ytelser : List<Ytelse> {
    /**
     * Perioden som dekker alle datoene vi har spurt minst én kilde om.
     * For sokos-utbetaldata spør vi ut måneden saksopplysningsperioden slutter i, men aldri etter dagens dato.
     * Når ung-sak er påslått, spør vi ung-sak til slutten av saksopplysningsperioden, så sluttdatoen i [oppslagsperiode] er den seneste av de to.
     * Dager etter dagens dato dekker derfor bare ung-sak, og dager etter saksopplysningsperioden til månedsslutt dekker bare sokos-utbetaldata.
     * Kun satt dersom vi har gjort et oppslag mot minst én kilde.
     */
    val oppslagsperiode: Periode?

    /** Kun satt dersom vi har gjort et oppslag. */
    val oppslagstidspunkt: LocalDateTime?

    /** Lagt på for bakoverkompabilitet */
    val value: List<Ytelse>

    /** Bruker har en eller flere treff innenfor oppslagsperioden. */
    data class Treff(
        override val value: Nel<Ytelse>,
        override val oppslagsperiode: Periode,
        override val oppslagstidspunkt: LocalDateTime,
    ) : Ytelser,
        List<Ytelse> by value

    /** Bruker har ingen treff innenfor oppslagsperioden */
    data class IngenTreff(
        override val oppslagsperiode: Periode,
        override val oppslagstidspunkt: LocalDateTime,
    ) : Ytelser,
        List<Ytelse> by emptyList() {
        override val value = emptyList<Ytelse>()
    }

    /**
     * Vi hadde ikke behandlingsgrunnlag for å slå opp ytelser.
     * Typisk at vi ikke har en tiltaksdeltakelsesperiode enda.
     */
    object IkkeBehandlingsgrunnlag : Ytelser, List<Ytelse> by emptyList() {
        override val oppslagsperiode = null
        override val value = emptyList<Ytelse>()
        override val oppslagstidspunkt = null
    }

    /** Denne featuren ble ikke implementert før medio juni 2025 og behandlinger før dette har ikke gjort oppslaget. */
    object BehandletFørFeature : Ytelser, List<Ytelse> by emptyList() {
        override val oppslagsperiode = null
        override val value = emptyList<Ytelse>()
        override val oppslagstidspunkt = null
    }

    companion object {
        fun fromList(
            ytelser: List<Ytelse>,
            oppslagsperiode: Periode,
            oppslagstidspunkt: LocalDateTime,
        ): Ytelser {
            return ytelser.toNonEmptyListOrNull()?.let { Treff(it, oppslagsperiode, oppslagstidspunkt) }
                ?: IngenTreff(
                    oppslagsperiode,
                    oppslagstidspunkt,
                )
        }
    }
}
