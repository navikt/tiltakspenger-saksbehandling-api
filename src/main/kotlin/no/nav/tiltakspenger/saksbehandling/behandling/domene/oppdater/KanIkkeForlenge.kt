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

    /**
     * Forlengelsen må starte [fraOgMed], som er den første dagen en tiltaksdeltakelse forlenges.
     * Forlenges ingen tiltaksdeltakelser før vedtaket slutter, er det dagen etter vedtaket.
     */
    data class MåStarte(val fraOgMed: LocalDate) : KanIkkeForlenge

    /**
     * Tiltaksdeltakelsen må forlenges fra og med [forlengesFraOgMed], som er dagen etter at den sist var innvilget i vedtaket.
     * Den kan ha hull senere i forlengelsen, men ikke forlenges fra en annen dag.
     */
    data class MåForlengesFra(
        val tiltaksdeltakerId: TiltaksdeltakerId,
        val forlengesFraOgMed: LocalDate,
    ) : KanIkkeForlenge

    /** Forlengelsen overlapper vedtaket, men innvilger ikke tiltaksdeltakelsen i hele [periode], der den er innvilget i vedtaket. */
    data class MåVidereføreVedtaket(
        val tiltaksdeltakerId: TiltaksdeltakerId,
        val periode: Periode,
    ) : KanIkkeForlenge

    /**
     * Barnetillegget saksbehandler har valgt, er ikke likt vedtaket som forlenges i [periode], der forlengelsen overlapper vedtaket.
     * Antall dager per meldeperiode kan endres der, men ikke barnetillegget.
     */
    data class MåVidereføreBarnetillegget(val periode: Periode) : KanIkkeForlenge

    /** Bare tiltaksdeltakelser med gyldig deltakelse kan forlenges. */
    data object KanIkkeHaReversertOpphør : KanIkkeForlenge

    /**
     * Forlengelsen overlapper et annet vedtak som innvilger, eller en stans eller et opphør som også gjelder tiltaksdeltakelsene som forlenges.
     * Se [no.nav.tiltakspenger.saksbehandling.vedtak.forlengelsenKanDekke].
     */
    data class OverlapperAndreVedtak(val forlengelsesperiode: Periode) : KanIkkeForlenge

    /** Tiltaksdeltakelsen var ikke innvilget i vedtaket som forlenges, eller varer ikke lenger enn vedtaket. */
    data class TiltaksdeltakelsenKanIkkeForlenges(val tiltaksdeltakerId: TiltaksdeltakerId) : KanIkkeForlenge

    /** Tiltaksdeltakelsen i saksopplysningene dekker ikke hele [periode] den forlenges for, eller finnes ikke lenger. */
    data class TiltaksdeltakelsenDekkerIkkeForlengelsen(val periode: Periode) : KanIkkeForlenge

    data class UgyldigBarnetillegg(
        val feil: no.nav.tiltakspenger.saksbehandling.barnetillegg.UgyldigBarnetillegg,
    ) : KanIkkeForlenge
}
