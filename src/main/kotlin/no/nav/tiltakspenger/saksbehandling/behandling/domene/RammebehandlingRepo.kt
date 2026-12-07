package no.nav.tiltakspenger.saksbehandling.behandling.domene

import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import java.time.LocalDateTime

interface RammebehandlingRepo {
    fun lagre(
        behandling: Rammebehandling,
        transactionContext: TransactionContext? = null,
    )

    fun oppdaterSimuleringMetadata(
        behandlingId: RammebehandlingId,
        originalResponseBody: String?,
        sessionContext: SessionContext,
    )

    fun hent(
        behandlingId: RammebehandlingId,
        sessionContext: SessionContext? = null,
    ): Rammebehandling

    fun hentBehandlingerTilDatadeling(limit: Int = 10): List<Rammebehandling>

    fun markerSendtTilDatadeling(id: RammebehandlingId, tidspunkt: LocalDateTime)

    fun taBehandlingSaksbehandler(
        rammebehandling: Rammebehandling,
        transactionContext: TransactionContext?,
    ): Boolean

    fun taBehandlingBeslutter(
        rammebehandling: Rammebehandling,
        sessionContext: SessionContext?,
    ): Boolean

    fun lagreHvisFortsattUnderBeslutning(
        rammebehandling: Rammebehandling,
        utøvendeBeslutter: Saksbehandler,
        transactionContext: TransactionContext?,
    ): Boolean

    fun angreBehandling(
        rammebehandling: Rammebehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean

    fun overtaSaksbehandler(
        rammebehandling: Rammebehandling,
        nåværendeSaksbehandler: String,
        transactionContext: TransactionContext?,
    ): Boolean

    fun overtaBeslutter(
        rammebehandling: Rammebehandling,
        nåværendeBeslutter: String,
        sessionContext: SessionContext?,
    ): Boolean

    /**
     * Lagrer at en saksbehandler har tatt over en automatisk behandlet rammebehandling som er klar til beslutning.
     * Hele raden skrives fra [rammebehandling], slik at et nullstilt resultat også lagres.
     * Lagres bare hvis raden fortsatt er klar til beslutning, tildelt den automatiske saksbehandleren, ikke satt på vent og er den samme innsendingen som ble lastet.
     *
     * @return true dersom behandlingen ble lagret, false dersom den er endret siden den ble lastet.
     */
    fun hentTilbake(
        rammebehandling: Rammebehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean

    /**
     * Lagrer de automatisk opprettede grunnene til [revurdering].
     * Er revurderingen ikke tildelt en saksbehandler, lagres også saksopplysningene, se [Revurdering.leggTilAutomatiskOpprettetGrunn].
     * [Rammebehandling.sistEndret] oppdateres ikke.
     * Lagres bare hvis den lagrede revurderingen fortsatt er ubestemt og klar til eller under behandling, og fortsatt er tildelt eller ikke tildelt en saksbehandler slik som [revurdering].
     * Grunnene lagres ikke av [lagre], slik at en samtidig lagring fra saksbehandler ikke overskriver dem.
     *
     * @return true dersom grunnene ble lagret, false dersom revurderingen er endret siden den ble lastet.
     */
    fun lagreAutomatiskOpprettedeGrunner(
        revurdering: Revurdering,
        transactionContext: TransactionContext?,
    ): Boolean

    /**
     * Lagrer hele [revurdering], som er tildelt og konvertert fra en ubestemt revurdering i samme handling.
     * Lagres bare hvis den lagrede revurderingen fortsatt er ubestemt, klar til behandling, ikke tildelt, ikke satt på vent og har de samme automatisk opprettede grunnene som [revurdering].
     * Slik overskrives verken en samtidig tildeling eller saksopplysningene jobben lagrer sammen med en ny grunn.
     *
     * @return true dersom revurderingen ble lagret, false dersom den er endret siden den ble lastet.
     */
    fun tildelOgKonverterUbestemtRevurdering(
        revurdering: Revurdering,
        transactionContext: TransactionContext?,
    ): Boolean

    /** Åpne automatiske søknadsbehandlinger som ikke venter (venter_til er null eller passert). */
    fun hentAutomatiskeSoknadsbehandlingIder(limit: Int): List<RammebehandlingId>

    /**
     * Revurderinger under automatisk behandling, eldste først.
     * Automatiske revurderinger behandles med en gang, så `venter_til` filtreres ikke på.
     */
    fun hentAutomatiskeRevurderingIder(limit: Int): List<RammebehandlingId>
}
