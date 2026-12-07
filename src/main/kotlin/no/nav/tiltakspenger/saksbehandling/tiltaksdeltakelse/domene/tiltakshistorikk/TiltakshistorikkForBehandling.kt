package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk

import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus

/**
 * Tiltakshistorikken som er relevant for en rammebehandling.
 * [utløsendeInnslag] er innslaget som førte til at behandlingen ble opprettet automatisk, dersom det finnes.
 * [harEndringEtterSistEndret] er true når vi har innhentet tiltakshistorikk med relevante endringer etter at behandlingen sist ble endret, mens behandlingen fortsatt er åpen.
 */
data class TiltakshistorikkForBehandling(
    val innslag: List<Tiltakshistorikkinnslag>,
    val utløsendeInnslag: Tiltakshistorikkinnslag?,
    val harEndringEtterSistEndret: Boolean,
)

private val statuserSomKanFåNyeEndringer = setOf(
    Rammebehandlingsstatus.KLAR_TIL_BEHANDLING,
    Rammebehandlingsstatus.UNDER_BEHANDLING,
    Rammebehandlingsstatus.KLAR_TIL_BESLUTNING,
    Rammebehandlingsstatus.UNDER_BESLUTNING,
)

/**
 * Plukker ut innslagene for tiltaksdeltakelsene i behandlingens saksopplysninger, innhentet fra behandlingen ble opprettet til den ble iverksatt eller avbrutt.
 * Innslag for tiltak som fratar rett tas med fra samme tidsrom, siden de sjelden er blant saksopplysningenes tiltaksdeltakelser, og jobben overlater dem til en åpen behandling.
 * Innslagene som er knyttet til behandlingen, som det som utløste en automatisk opprettet behandling og senere grunner i en ubestemt revurdering, tas alltid med.
 */
fun List<Tiltakshistorikkinnslag>.forBehandling(behandling: Rammebehandling): TiltakshistorikkForBehandling {
    val innslag = this
        .filter { it.erKnyttetTil(behandling) || (it.gjelderTiltakIBehandlingen(behandling) && it.erInnhentetMensÅpen(behandling)) }
        .sortedBy { it.innhentet }
    val utløsende = innslag.firstOrNull { it.erKnyttetTil(behandling) }
    // Det utløsende innslaget lagres etter at behandlingen er opprettet, og skal ikke regnes som en ny endring.
    val harEndringEtterSistEndret = behandling.status in statuserSomKanFåNyeEndringer &&
        innslag.any { it != utløsende && it.harRelevantEndring && it.innhentet.isAfter(behandling.sistEndret) }
    return TiltakshistorikkForBehandling(
        innslag = innslag,
        utløsendeInnslag = utløsende,
        harEndringEtterSistEndret = harEndringEtterSistEndret,
    )
}

/** Innslaget utløste behandlingen, eller ble lagt til som en senere grunn i den. */
private fun Tiltakshistorikkinnslag.erKnyttetTil(behandling: Rammebehandling): Boolean = behandlingId == behandling.id

/** Innslaget gjelder en av tiltaksdeltakelsene i behandlingens saksopplysninger, eller et tiltak som fratar rett. */
private fun Tiltakshistorikkinnslag.gjelderTiltakIBehandlingen(behandling: Rammebehandling): Boolean =
    verdi is TiltaksdeltakelseRelevant.FratarRett ||
        behandling.saksopplysninger.tiltaksdeltakelser.any { it.internDeltakelseId == tiltaksdeltakerId }

/** Innslaget er innhentet fra behandlingen ble opprettet, og til og med den ble iverksatt eller avbrutt. */
private fun Tiltakshistorikkinnslag.erInnhentetMensÅpen(behandling: Rammebehandling): Boolean {
    val avsluttet = behandling.iverksattTidspunkt ?: behandling.avbrutt?.tidspunkt
    return !innhentet.isBefore(behandling.opprettet) && (avsluttet == null || !innhentet.isAfter(avsluttet))
}
