package no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater

import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import java.time.LocalDate

/**
 * Forventede feil når saksbehandler oppdaterer en forlengelse.
 */
sealed interface KanIkkeForlenge : KanIkkeOppdatereBehandling {

    /**
     * Et annet vedtak er iverksatt etter at forlengelsen ble opprettet, og vedtaket kan ikke lenger forlenges fra samme dag.
     * Saksbehandler må avbryte forlengelsen og starte en ny.
     */
    data object VedtaketKanIkkeLengerForlenges : KanIkkeForlenge

    /** Forlengelsen må starte dagen etter vedtaket som forlenges, [forlengesFraOgMed]. */
    data class MåStarteDagenEtterVedtaket(val forlengesFraOgMed: LocalDate) : KanIkkeForlenge

    /** Det finnes dager i [forlengelsesperiode] uten innvilgelsesperiode. */
    data class KanIkkeHaHull(val forlengelsesperiode: Periode) : KanIkkeForlenge

    /** Bare tiltaksdeltakelser med gyldig deltakelse kan forlenges. */
    data object KanIkkeHaReversertOpphør : KanIkkeForlenge

    data class OverlapperAndreVedtak(val forlengelsesperiode: Periode) : KanIkkeForlenge

    /** Tiltaksdeltakelsen var ikke innvilget i vedtaket som forlenges, eller varer ikke lenger enn vedtaket. */
    data class TiltaksdeltakelsenKanIkkeForlenges(val tiltaksdeltakerId: TiltaksdeltakerId) : KanIkkeForlenge

    /** Tiltaksdeltakelsen i saksopplysningene dekker ikke hele [periode] den forlenges for, eller finnes ikke lenger. */
    data class TiltaksdeltakelsenDekkerIkkeForlengelsen(val periode: Periode) : KanIkkeForlenge

    data class UgyldigBarnetillegg(
        val feil: no.nav.tiltakspenger.saksbehandling.barnetillegg.UgyldigBarnetillegg,
    ) : KanIkkeForlenge
}
