package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import arrow.core.Nel
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import java.time.LocalDateTime

/**
 * Brukers søknader om dagpenger i ny dagpengeløsning, hentet fra dp-datadeling, nyeste først.
 * dp-datadeling avgrenser ikke søknadene på periode, så alle søknadene til bruker er med.
 */
sealed interface Dagpengesøknader : List<Dagpengesøknad> {
    val oppslagstidspunkt: LocalDateTime?
    val value: List<Dagpengesøknad>

    data class Treff(
        override val value: Nel<Dagpengesøknad>,
        override val oppslagstidspunkt: LocalDateTime,
    ) : Dagpengesøknader,
        List<Dagpengesøknad> by value

    data class IngenTreff(
        override val oppslagstidspunkt: LocalDateTime,
    ) : Dagpengesøknader,
        List<Dagpengesøknad> by emptyList() {
        override val value = emptyList<Dagpengesøknad>()
    }

    /** Uten en saksopplysningsperiode har vi ikke grunnlag for å gjøre oppslaget, på samme måte som for dagpengeperiodene. */
    object IkkeBehandlingsgrunnlag : Dagpengesøknader, List<Dagpengesøknad> by emptyList() {
        override val value = emptyList<Dagpengesøknad>()
        override val oppslagstidspunkt = null
    }

    /**
     * Oppslaget av dagpengesøknader ble lagt til i 2026, og behandlinger før dette har ikke gjort oppslaget.
     * Brukes også så lenge oppslaget er avslått, slik det er i prod.
     */
    object BehandletFørFeature : Dagpengesøknader, List<Dagpengesøknad> by emptyList() {
        override val value = emptyList<Dagpengesøknad>()
        override val oppslagstidspunkt = null
    }

    companion object {
        fun fromList(
            dagpengesøknader: List<Dagpengesøknad>,
            oppslagstidspunkt: LocalDateTime,
        ): Dagpengesøknader {
            return dagpengesøknader
                .sortedByDescending { it.innsendt }
                .toNonEmptyListOrNull()
                ?.let { Treff(it, oppslagstidspunkt) }
                ?: IngenTreff(oppslagstidspunkt)
        }
    }
}
