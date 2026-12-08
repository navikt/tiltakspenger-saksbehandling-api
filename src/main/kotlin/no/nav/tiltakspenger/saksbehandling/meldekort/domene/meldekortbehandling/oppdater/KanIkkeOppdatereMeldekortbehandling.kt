package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater

import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId

sealed interface KanIkkeOppdatereMeldekortbehandling {
    data object MeldekortperiodenKanIkkeVæreFremITid : KanIkkeOppdatereMeldekortbehandling

    data object IngenDagerGirRett : KanIkkeOppdatereMeldekortbehandling

    data object KanIkkeDistribuereVedtaksbrevUtenJournalføring : KanIkkeOppdatereMeldekortbehandling

    /** Distribusjon av vedtaksbrev er foreløpig kun tillatt når behandlingen korrigerer en tidligere behandlet meldeperiode. */

    data class ForMangeDagerUtfylt(
        val antallUtfylt: Int,
        val maksAntall: Int,
    ) : KanIkkeOppdatereMeldekortbehandling

    /** En meldeperiodekjede kan bare være omfattet av én åpen meldekortbehandling om gangen. */
    data class KjedeErUnderBehandling(
        val kjedeIder: Set<MeldeperiodeKjedeId>,
    ) : KanIkkeOppdatereMeldekortbehandling

    /** En annen behandling tok kjedene mens behandlingen ble oppdatert, så oppdateringen bygger på et utdatert bilde av saken. */
    data class KjedeBleTattSamtidig(
        val kjedeIder: Set<MeldeperiodeKjedeId>,
    ) : KanIkkeOppdatereMeldekortbehandling

    /**
     * Behandlingen er endret siden saksbehandleren hentet den, for eksempel fordi automatisk behandling har lagt et nytt meldekort i akkumulatoren.
     * Oppdateringen ville ellers overskrevet endringen.
     */
    data object BehandlingenErEndretSamtidig : KanIkkeOppdatereMeldekortbehandling
}
