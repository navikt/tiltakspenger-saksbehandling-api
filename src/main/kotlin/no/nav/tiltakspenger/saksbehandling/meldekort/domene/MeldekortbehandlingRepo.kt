package no.nav.tiltakspenger.saksbehandling.meldekort.domene

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import java.time.LocalDateTime

interface MeldekortbehandlingRepo {

    /**
     * @param simuleringMedMetadata Vi tar inn denne separat, slik at vi slipper ha metadata i Meldekortbehandling (domenemodellen).
     * Det er kun den "tolkede" simuleringen som hentes ut igjen, mens metadataen hentes ikke ut igjen; kun tenkt brukt til debug/notoritet.
     */
    fun lagre(
        meldekortbehandling: Meldekortbehandling,
        simuleringMedMetadata: SimuleringMedMetadata?,
        transactionContext: TransactionContext?,
    )

    /**
     * Oppdaterer ikke [no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering] eller [SimuleringMedMetadata].
     * [Meldekortbehandling.erAkkumulator] kan bare slås av herfra, slik at en utdatert kopi ikke gjør behandlingen til en akkumulator igjen.
     */
    fun oppdater(
        meldekortbehandling: Meldekortbehandling,
        transactionContext: TransactionContext? = null,
    )

    /**
     * Oppdaterer [SimuleringMedMetadata] eller nuller den ut.
     * [Meldekortbehandling.erAkkumulator] kan bare slås av herfra, slik at en utdatert kopi ikke gjør behandlingen til en akkumulator igjen.
     */
    fun oppdater(
        meldekortbehandling: Meldekortbehandling,
        simuleringMedMetadata: SimuleringMedMetadata?,
        transactionContext: TransactionContext?,
    )

    fun hentForSakId(
        sakId: SakId,
        sessionContext: SessionContext? = null,
    ): Meldekortbehandlinger?

    fun hent(
        meldekortId: MeldekortId,
        sessionContext: SessionContext? = null,
    ): Meldekortbehandling?

    fun overtaSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        nåværendeSaksbehandler: String,
        transactionContext: TransactionContext? = null,
    ): Boolean

    fun overtaBeslutter(
        meldekortId: MeldekortId,
        nyBeslutter: Saksbehandler,
        nåværendeBeslutter: String,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext? = null,
    ): Boolean

    fun taBehandlingSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        transactionContext: TransactionContext? = null,
    ): Boolean

    fun taBehandlingBeslutter(
        meldekortId: MeldekortId,
        beslutter: Saksbehandler,
        meldekortbehandlingStatus: MeldekortbehandlingStatus,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext? = null,
    ): Boolean

    fun leggTilbakeBehandlingSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        nåværendeSaksbehandler: Saksbehandler,
        transactionContext: TransactionContext? = null,
    ): Boolean

    fun leggTilbakeBehandlingBeslutter(
        meldekortId: MeldekortId,
        nåværendeBeslutter: Saksbehandler,
        meldekortbehandlingStatus: MeldekortbehandlingStatus,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext? = null,
    ): Boolean

    fun angreBehandling(
        meldekortbehandling: Meldekortbehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean

    fun oppdaterHvisFortsattUnderBeslutning(
        meldekortbehandling: Meldekortbehandling,
        utøvendeBeslutter: Saksbehandler,
        transactionContext: TransactionContext? = null,
    ): Boolean

    /**
     * Lagrer kjedene, prioriteringen og [Meldekortbehandling.sistEndret] til en åpen akkumulator.
     * En åpen akkumulator har aldri vært tatt av en saksbehandler, så den har verken beregning, simulering eller utbetalingskontroll å lagre.
     * Oppdaterer bare dersom akkumulatoren fortsatt er åpen og sist endret ved [forventetSistEndret], slik at endringer gjort i mellomtiden ikke overskrives.
     *
     * @return true dersom akkumulatoren ble oppdatert, false dersom den er endret i mellomtiden eller ikke lenger er en åpen akkumulator.
     */
    fun oppdaterAkkumulator(
        akkumulator: Meldekortbehandling,
        forventetSistEndret: LocalDateTime,
        transactionContext: TransactionContext? = null,
    ): Boolean

    fun hentBehandlingerTilDatadeling(limit: Int = 10): List<Meldekortbehandling>

    fun markerBehandlingSendtTilDatadeling(meldekortId: MeldekortId, tidspunkt: LocalDateTime)

    /**
     * Låser sakens meldekortbehandlinger mot samtidige endringer av hvilke kjeder de omfatter, fram til transaksjonen avsluttes.
     * Tas før sakens behandlinger hentes på nytt og sjekkes, når en behandling opprettes eller oppdateres.
     * Uten låsen kan automatisk og manuell behandling begge se en kjede som ledig og lagre hver sin behandling av den.
     */
    fun låsKjedeendringer(
        sakId: SakId,
        transactionContext: TransactionContext,
    )
}
