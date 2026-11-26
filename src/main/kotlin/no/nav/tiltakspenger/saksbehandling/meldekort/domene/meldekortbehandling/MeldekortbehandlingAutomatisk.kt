package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.logging.maskert
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.beregning.Utbetalingskontroll
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.Avbrutt
import no.nav.tiltakspenger.saksbehandling.felles.MeldekortbehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.Ventestatus
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagebehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import java.time.Clock
import java.time.LocalDateTime

private val logger = KotlinLogging.logger {}

/**
 * Denne er iverksatt/godkjent.
 * Gjelder kun tilstanden AUTOMATISK_BEHANDLET
 */
data class MeldekortBehandletAutomatisk(
    override val id: MeldekortId,
    override val sakId: SakId,
    override val saksnummer: Saksnummer,
    override val fnr: Fnr,
    override val opprettet: LocalDateTime,
    override val simulering: Simulering?,
    override val navkontor: Navkontor,
    override val status: MeldekortbehandlingStatus,
    override val sistEndret: LocalDateTime,
    override val meldeperioder: Meldeperiodebehandlinger,
) : Meldekortbehandling.Behandlet {
    // Automatiske behandlinger iverksettes umiddelbart
    override val iverksattTidspunkt = opprettet
    override val sendtTilBeslutning = opprettet

    override val saksbehandler = AUTOMATISK_SAKSBEHANDLER_ID
    override val beslutter = AUTOMATISK_SAKSBEHANDLER_ID

    override val begrunnelse = null
    override val fritekstTilVedtaksbrev = null

    override val attesteringer = Attesteringer.empty()
    override val avbrutt: Avbrutt? = null
    override val skalJournalføreVedtaksbrev: Boolean = true
    override val skalDistribuereVedtaksbrev: Boolean = true
    override val skalJournalføreNotat: Boolean = false
    override val beslutterEndringer: MeldekortbehandlingBeslutterEndringer = MeldekortbehandlingBeslutterEndringer(
        skalJournalføreNotat = null,
        skalJournalføreVedtaksbrev = null,
        skalDistribuereVedtaksbrev = null,
    )
    override val prioritering: Prioritering? = null

    override val ventestatus: Ventestatus = Ventestatus()
    override val klagebehandling: Klagebehandling? = null
    override val erAkkumulator: Boolean = false

    /** Automatiske behandlinger går rett til iverksettelse uten et steg der grunnlaget kan rekke å endre seg. */
    override val utbetalingskontroll: Utbetalingskontroll? = null

    override val beregning: Beregning get() = meldeperioder.beregning!!

    /**
     * Det nyeste av meldekortene fra bruker som behandlingen er knyttet til, og som er grunnlaget for behandlingen.
     * De eldre var ubehandlede da behandlingen ble opprettet, og er erstattet av dette, se [harNyereUbehandletMeldekort].
     */
    val brukersMeldekort: BrukersMeldekort by lazy { meldeperioder.single().brukersMeldekort.last() }

    init {
        meldeperioder.single().brukersMeldekort.let { alle ->
            require(alle.isNotEmpty()) {
                "En automatisk behandling må være knyttet til minst ett meldekort fra bruker"
            }
            require(alle.dropLast(1).all { it.mottatt <= alle.last().mottatt }) {
                "Meldekortet fra bruker som er grunnlaget for en automatisk behandling, må være det nyeste den er knyttet til"
            }
        }
        require(status === MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET) {
            "Ugyldig status for automatisk behandling: $status"
        }
        require(!ingenDagerGirRett) {
            "Kan ikke automatisk behandle meldekort når ingen dager gir rett"
        }
        require(meldeperioder.size == 1) {
            "Automatiske meldekortbehandlinger skal kun ha en meldeperiode"
        }
    }

    override fun oppdaterSimulering(simulering: Simulering?): Meldekortbehandling {
        throw IllegalStateException("Kan ikke oppdatere simulering på automatisk behandlet meldekort")
    }

    override fun oppdaterUtbetalingskontroll(oppdatertKontroll: Utbetalingskontroll?, clock: Clock): Meldekortbehandling {
        throw IllegalStateException("Kan ikke oppdatere utbetalingskontroll på automatisk behandlet meldekort")
    }

    override fun oppdaterKlagebehandling(klagebehandling: Klagebehandling): Meldekortbehandling {
        throw IllegalStateException("Automatisk behandlet meldekort kan ikke ha klagebehandling")
    }
}

/** Simuleringen må gå gjennom, slik at den kan avdekke feilutbetalinger, justeringer og tidligere utbetalinger. */
suspend fun Sak.opprettAutomatiskMeldekortbehandling(
    brukersMeldekort: BrukersMeldekort,
    hentNavkontor: suspend (fnr: Fnr) -> Navkontor,
    clock: Clock,
    simuler: suspend (behandling: Meldekortbehandling, navkontor: Navkontor) -> Either<KunneIkkeSimulere, SimuleringMedMetadata>,
): Either<MeldekortBehandletAutomatiskStatus, Pair<MeldekortBehandletAutomatisk, SimuleringMedMetadata>> {
    validerAutomatiskMeldekortbehandling(brukersMeldekort, clock).onLeft {
        return it.left()
    }

    val navkontor = Either.catch {
        hentNavkontor(fnr)
    }.getOrElse {
        with("Kunne ikke hente navkontor for sak $id") {
            logger.error(it.maskert()) { this }
            Sikkerlogg.error(it) { "$this - fnr ${fnr.verdi}" }
        }
        return MeldekortBehandletAutomatiskStatus.HENTE_NAVKONTOR_FEILET.left()
    }

    val meldekortbehandlingId = MeldekortId.random()

    // Valideringen har sikret at ingen nyere meldekort på kjeden er ubehandlet, så dette er det nyeste.
    val eldreUbehandlede = ubehandledeBrukersMeldekort(brukersMeldekort.kjedeId).filter { it.id != brukersMeldekort.id }

    val tidspunkt = nå(clock)

    val type = if (this.meldekortbehandlinger.hentIkkeAvbrutteBehandlingerForKjede(brukersMeldekort.kjedeId).isEmpty()) {
        MeldeperiodebehandlingType.FØRSTE_BEHANDLING
    } else {
        MeldeperiodebehandlingType.KORRIGERING
    }

    val beregning = this.beregnMeldekort(
        meldekortIdSomBeregnes = meldekortbehandlingId,
        meldeperioderSomBeregnes = nonEmptyListOf(brukersMeldekort.tilUtfyltMeldeperiode()),
        beregningstidspunkt = tidspunkt,
    )

    val meldekortBehandletAutomatisk = MeldekortBehandletAutomatisk(
        id = meldekortbehandlingId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        opprettet = tidspunkt,
        navkontor = navkontor,
        status = MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET,
        simulering = null,
        sistEndret = tidspunkt,
        meldeperioder = Meldeperiodebehandlinger(
            meldeperioder = nonEmptyListOf(
                brukersMeldekort.tilMeldeperiodebehandling(
                    type = type,
                    meldekortbehandlingId = meldekortbehandlingId,
                    erstattede = eldreUbehandlede,
                ).markerBrukersMeldekortSomBehandlet(),
            ),
            beregning = beregning,
        ),
    )

    val simulering = simuler(meldekortBehandletAutomatisk, navkontor).getOrElse {
        // Simuleringsklienten logger feil selv.
        return MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET.left()
    }

    // En korrigering behandles bare automatisk så lenge den kun erstatter en utbetaling oppdragssystemet ikke har utbetalt ennå.
    // Unntaket er en korrigering etter endret rett, der feilutbetaling og justering likevel stoppes av simuleringen.
    if (type == MeldeperiodebehandlingType.KORRIGERING &&
        simulering.simulering.harTidligereUtbetaling &&
        !brukersMeldekort.erKorrigeringEtterEndretRett(meldekortbehandlinger.hentBehandledeMeldekortForKjede(brukersMeldekort.kjedeId))
    ) {
        return MeldekortBehandletAutomatiskStatus.HAR_TIDLIGERE_UTBETALING.left()
    }

    return Pair(meldekortBehandletAutomatisk.copy(simulering = simulering.simulering), simulering).right()
}
