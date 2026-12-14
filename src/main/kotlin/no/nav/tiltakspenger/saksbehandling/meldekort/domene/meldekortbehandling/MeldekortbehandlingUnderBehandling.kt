package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.beregning.Utbetalingskontroll
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.Avbrutt
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.MeldekortbehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.Ventestatus
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagebehandling
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.klage.domene.hentKlagebehandling
import no.nav.tiltakspenger.saksbehandling.klage.domene.vurder.oppdaterBehandlingId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.KanIkkeOppdatereMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.KanIkkeSendeMeldekortbehandlingTilBeslutter
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.SendMeldekortbehandlingTilBeslutterKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.service.KanIkkeOppretteMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import java.time.Clock
import java.time.LocalDateTime

/**
 * Brukes for tilstandene KLAR_TIL_BEHANDLING og UNDER_BEHANDLING
 *
 * @param beslutter Beholdes etter en underkjenning, slik at behandlingen går rett tilbake til samme beslutter ved ny sending til beslutning.
 */
data class MeldekortUnderBehandling(
    override val id: MeldekortId,
    override val sakId: SakId,
    override val saksnummer: Saksnummer,
    override val fnr: Fnr,
    override val opprettet: LocalDateTime,
    override val navkontor: Navkontor,
    override val saksbehandler: String?,
    override val beslutter: String?,
    override val begrunnelse: Begrunnelse?,
    override val attesteringer: Attesteringer,
    override val sendtTilBeslutning: LocalDateTime?,
    override val simulering: Simulering?,
    override val utbetalingskontroll: Utbetalingskontroll?,
    override val status: MeldekortbehandlingStatus,
    override val sistEndret: LocalDateTime,
    override val fritekstTilVedtaksbrev: FritekstTilVedtaksbrev?,
    override val skalJournalføreVedtaksbrev: Boolean,
    override val skalDistribuereVedtaksbrev: Boolean,
    override val skalJournalføreNotat: Boolean,
    override val beslutterEndringer: MeldekortbehandlingBeslutterEndringer,
    override val prioritering: Prioritering?,
    override val meldeperioder: Meldeperiodebehandlinger?,
    override val ventestatus: Ventestatus,
    override val klagebehandling: Klagebehandling?,
    override val erAkkumulator: Boolean,
) : Meldekortbehandling {
    override val avbrutt: Avbrutt? = null
    override val iverksattTidspunkt = null

    /** Totalsummen for meldeperioden */
    override val beløpTotal = beregning?.totalBeløp
    override val ordinærBeløp = beregning?.ordinærBeløp
    override val barnetilleggBeløp = beregning?.barnetilleggBeløp

    suspend fun oppdater(
        kommando: OppdaterMeldekortbehandlingKommando,
        oppdatertePerioder: Meldeperiodebehandlinger?,
        simuler: suspend (Meldekortbehandling) -> Either<KunneIkkeSimulere, SimuleringMedMetadata>,
        clock: Clock,
    ): Either<KanIkkeOppdatereMeldekortbehandling, Pair<MeldekortUnderBehandling, SimuleringMedMetadata?>> {
        validerSaksbehandlerOgTilstand(kommando.saksbehandler, oppdatertePerioder, clock).onLeft {
            return it.tilKanIkkeOppdatereMeldekort().left()
        }

        if (kommando.skalDistribuereVedtaksbrev && !kommando.skalJournalføreVedtaksbrev) {
            return KanIkkeOppdatereMeldekortbehandling.KanIkkeDistribuereVedtaksbrevUtenJournalføring.left()
        }

        val oppdatertBehandling = this.copy(
            meldeperioder = oppdatertePerioder,
            begrunnelse = kommando.begrunnelse,
            fritekstTilVedtaksbrev = kommando.fritekstTilVedtaksbrev,
            skalJournalføreVedtaksbrev = kommando.skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = kommando.skalDistribuereVedtaksbrev,
            skalJournalføreNotat = kommando.skalJournalføreNotat,
            prioritering = kommando.prioritering,
            sistEndret = nå(clock),
        )

        // TODO jah: I første omgang kjører vi simulering som best effort.
        // Men dersom den feiler, er det viktig at vi nuller den ut.
        // Også kan vi senere tvinge den på, evt. kunne ha et flagg som dropper kjøre simulering.
        // En behandling uten meldeperioder har ingen beregning å simulere.
        val simuleringMedMetadata = if (oppdatertePerioder == null) null else simuler(oppdatertBehandling).getOrElse { null }

        return Pair(
            oppdatertBehandling.oppdaterSimulering(simulering = simuleringMedMetadata?.simulering) as MeldekortUnderBehandling,
            simuleringMedMetadata,
        ).right()
    }

    fun sendTilBeslutter(
        kommando: SendMeldekortbehandlingTilBeslutterKommando,
        clock: Clock,
    ): Either<KanIkkeSendeMeldekortbehandlingTilBeslutter, MeldekortbehandlingManuell> {
        val meldeperioder = this.meldeperioder
            ?: return KanIkkeSendeMeldekortbehandlingTilBeslutter.IngenMeldeperioder.left()

        validerSaksbehandlerOgTilstand(kommando.saksbehandler, meldeperioder, clock).onLeft {
            return it.tilKanIkkeSendeMeldekortTilBeslutter().left()
        }

        if (skalJournalføreNotat && begrunnelse == null) {
            return KanIkkeSendeMeldekortbehandlingTilBeslutter.MåHaBegrunnelseForÅJournalføreNotat.left()
        }

        // Behandlingen går rett tilbake til samme beslutter dersom den kommer fra en underkjenning.
        val status =
            if (beslutter == null) MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING else MeldekortbehandlingStatus.UNDER_BESLUTNING
        val sendtTilBeslutning = nå(clock)

        return MeldekortbehandlingManuell(
            id = this.id,
            sakId = this.sakId,
            saksnummer = this.saksnummer,
            fnr = this.fnr,
            opprettet = this.opprettet,
            simulering = this.simulering,
            utbetalingskontroll = this.utbetalingskontroll,
            saksbehandler = this.saksbehandler!!,
            sendtTilBeslutning = sendtTilBeslutning,
            beslutter = this.beslutter,
            status = status,
            iverksattTidspunkt = null,
            navkontor = this.navkontor,
            begrunnelse = this.begrunnelse,
            attesteringer = this.attesteringer.leggTil(
                Attestering.SendtTilBeslutning(
                    tidspunkt = sendtTilBeslutning,
                    utførtAv = kommando.saksbehandler.navIdent,
                    meldingTilBeslutter = kommando.meldingTilBeslutter,
                ),
            ),
            sistEndret = sendtTilBeslutning,
            fritekstTilVedtaksbrev = this.fritekstTilVedtaksbrev,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            // Ved å sende til beslutning på nytt har saksbehandler akseptert beslutters endringer.
            beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
                skalJournalføreVedtaksbrev = null,
                skalDistribuereVedtaksbrev = null,
            ),
            prioritering = prioritering,
            meldeperioder = meldeperioder,
            ventestatus = ventestatus,
            klagebehandling = klagebehandling,
            erAkkumulator = erAkkumulator,
        ).right()
    }

    sealed interface TilgangEllerTilstandsfeil {

        data object MeldekortperiodenKanIkkeVæreFremITid : TilgangEllerTilstandsfeil

        data object IngenDagerGirRett : TilgangEllerTilstandsfeil

        fun tilKanIkkeOppdatereMeldekort(): KanIkkeOppdatereMeldekortbehandling {
            return when (this) {
                is MeldekortperiodenKanIkkeVæreFremITid -> KanIkkeOppdatereMeldekortbehandling.MeldekortperiodenKanIkkeVæreFremITid
                is IngenDagerGirRett -> KanIkkeOppdatereMeldekortbehandling.IngenDagerGirRett
            }
        }

        fun tilKanIkkeSendeMeldekortTilBeslutter(): KanIkkeSendeMeldekortbehandlingTilBeslutter {
            return when (this) {
                is MeldekortperiodenKanIkkeVæreFremITid -> KanIkkeSendeMeldekortbehandlingTilBeslutter.MeldekortperiodenKanIkkeVæreFremITid
                is IngenDagerGirRett -> KanIkkeSendeMeldekortbehandlingTilBeslutter.KanIkkeOppdatere(KanIkkeOppdatereMeldekortbehandling.IngenDagerGirRett)
            }
        }
    }

    private fun validerSaksbehandlerOgTilstand(
        saksbehandler: Saksbehandler,
        perioder: Meldeperiodebehandlinger?,
        clock: Clock,
    ): Either<TilgangEllerTilstandsfeil, Unit> {
        krevSaksbehandlerRolle(saksbehandler)
        require(saksbehandler.navIdent == this.saksbehandler)

        if (perioder?.ingenDagerGirRett == true) {
            return TilgangEllerTilstandsfeil.IngenDagerGirRett.left()
        }

        if (this.status != MeldekortbehandlingStatus.UNDER_BEHANDLING) {
            throw IllegalStateException("Status må være UNDER_BEHANDLING. Kan ikke oppdatere meldekortbehandling når behandlingen har status ${this.status}. Utøvende saksbehandler: $saksbehandler.")
        }

        if (perioder != null && !perioder.erKlarTilUtfylling(clock)) {
            // John har avklart med Sølvi og Taulant at vi bør ha en begrensning på at vi kan fylle ut et meldekort hvis dagens dato er innenfor meldekortperioden eller senere.
            // Dette kan endres på ved behov.
            return TilgangEllerTilstandsfeil.MeldekortperiodenKanIkkeVæreFremITid.left()
        }

        return Unit.right()
    }

    override fun oppdaterSimulering(simulering: Simulering?): Meldekortbehandling {
        require(status == MeldekortbehandlingStatus.UNDER_BEHANDLING) {
            "Kan kun oppdatere simulering på meldekortbehandling dersom status er UNDER_BEHANDLING. Status er $status, sakId: $sakId, id: $id"
        }
        return this.copy(simulering = simulering)
    }

    override fun oppdaterUtbetalingskontroll(oppdatertKontroll: Utbetalingskontroll?, clock: Clock): Meldekortbehandling {
        require(status == MeldekortbehandlingStatus.UNDER_BEHANDLING) {
            "Kan kun oppdatere utbetalingskontroll på meldekortbehandling dersom status er UNDER_BEHANDLING. Status er $status, sakId: $sakId, id: $id"
        }
        return this.copy(
            utbetalingskontroll = oppdatertKontroll,
            sistEndret = nå(clock),
        )
    }

    override fun oppdaterKlagebehandling(klagebehandling: Klagebehandling): Meldekortbehandling {
        require(this.klagebehandling?.id == klagebehandling.id) {
            "Kan ikke oppdatere meldekortbehandling $id med en annen klagebehandling enn den er knyttet til"
        }
        return this.copy(klagebehandling = klagebehandling)
    }

    init {
        require(status == MeldekortbehandlingStatus.UNDER_BEHANDLING || status == MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING) {
            "Status på meldekort under behandling må være UNDER_BEHANDLING eller KLAR_TIL_BEHANDLING"
        }
        initKlagebehandling()
    }
}

fun Sak.opprettManuellMeldekortbehandling(
    kjedeId: MeldeperiodeKjedeId,
    navkontor: Navkontor,
    saksbehandler: Saksbehandler,
    klagebehandlingId: KlagebehandlingId?,
    clock: Clock,
): Either<KanIkkeOppretteMeldekortbehandling, Pair<Sak, MeldekortUnderBehandling>> {
    return opprettManuellMeldekortbehandling(
        kjedeIder = nonEmptyListOf(kjedeId),
        navkontor = navkontor,
        saksbehandler = saksbehandler,
        klagebehandlingId = klagebehandlingId,
        clock = clock,
    )
}

/**
 * Oppretter en manuell meldekortbehandling som omfatter null, én eller flere meldeperiodekjeder.
 * Uten kjeder blir behandlingen tom, og saksbehandler legger til meldeperioder etter at den er opprettet.
 * Meldeperiodene sorteres etter periode, og hver kjede får sin egen [MeldeperiodebehandlingType] basert på om kjeden er behandlet fra før.
 * Hver meldeperiode knyttes til de ubehandlede meldekortene fra bruker på kjeden, se [ubehandledeBrukersMeldekort].
 * Behandlingen arver prioriteringen til en korrigering fra bruker som venter på behandling av en av kjedene, se [prioriteringFraKorrigeringSomVenterPåBehandling].
 * Krever at [saksbehandler] har rollen saksbehandler eller beslutter, og kaster [no.nav.tiltakspenger.saksbehandling.felles.exceptions.TilgangException] ellers.
 */
fun Sak.opprettManuellMeldekortbehandling(
    kjedeIder: List<MeldeperiodeKjedeId>,
    navkontor: Navkontor,
    saksbehandler: Saksbehandler,
    klagebehandlingId: KlagebehandlingId?,
    clock: Clock,
): Either<KanIkkeOppretteMeldekortbehandling, Pair<Sak, MeldekortUnderBehandling>> {
    krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
    kjedeIder.groupBy { it }.filterValues { it.size > 1 }.keys.let {
        if (it.isNotEmpty()) {
            return KanIkkeOppretteMeldekortbehandling.DuplikateKjeder(it).left()
        }
    }

    this.meldekortbehandlinger.kjederMedAnnenÅpenBehandling(kjedeIder).let {
        if (it.isNotEmpty()) {
            return KanIkkeOppretteMeldekortbehandling.KjedeErUnderBehandling(it).left()
        }
    }

    val meldekortId = MeldekortId.random()
    val nå = nå(clock)

    return nyMeldekortUnderBehandling(
        meldekortId = meldekortId,
        kjedeIder = kjedeIder,
        navkontor = navkontor,
        saksbehandler = saksbehandler.navIdent,
        status = MeldekortbehandlingStatus.UNDER_BEHANDLING,
        erAkkumulator = false,
        opprettet = nå,
        prioritering = prioriteringFraKorrigeringSomVenterPåBehandling(kjedeIder),
        klagebehandling = klagebehandlingId?.let {
            val klagebehandling = hentKlagebehandling(it)

            // verifiserer at vi har et meldekortvedtak vedtak som kan klages på
            this.vedtaksliste.meldekortvedtaksliste.single { it.id == klagebehandling.formkrav.vedtakDetKlagesPå }

            klagebehandling.oppdaterBehandlingId(
                behandlingId = meldekortId,
                saksbehandler = saksbehandler,
                sistEndret = nå,
            )
        },
    ).let {
        Pair(
            this.leggTilMeldekortbehandling(it),
            it,
        ).right()
    }
}

/**
 * Bygger en ny behandling av [kjedeIder], der hver kjede får en meldeperiodebehandling fra [nyMeldeperiodebehandling].
 * Uten kjeder blir behandlingen tom.
 * Kalleren må ha sjekket at ingen av kjedene har en annen åpen behandling.
 */
fun Sak.nyMeldekortUnderBehandling(
    meldekortId: MeldekortId,
    kjedeIder: List<MeldeperiodeKjedeId>,
    navkontor: Navkontor,
    saksbehandler: String?,
    status: MeldekortbehandlingStatus,
    erAkkumulator: Boolean,
    opprettet: LocalDateTime,
    prioritering: Prioritering?,
    klagebehandling: Klagebehandling?,
): MeldekortUnderBehandling {
    val meldeperiodebehandlinger = kjedeIder
        .map { nyMeldeperiodebehandling(it, meldekortId) }
        .sortedBy { it.periode.fraOgMed }

    return MeldekortUnderBehandling(
        id = meldekortId,
        sakId = this.id,
        saksnummer = this.saksnummer,
        fnr = this.fnr,
        opprettet = opprettet,
        navkontor = navkontor,
        saksbehandler = saksbehandler,
        beslutter = null,
        begrunnelse = null,
        attesteringer = Attesteringer.empty(),
        sendtTilBeslutning = null,
        simulering = null,
        utbetalingskontroll = null,
        status = status,
        sistEndret = opprettet,
        fritekstTilVedtaksbrev = null,
        meldeperioder = meldeperiodebehandlinger.toNonEmptyListOrNull()?.let {
            Meldeperiodebehandlinger(meldeperioder = it, beregning = null)
        },
        skalJournalføreVedtaksbrev = true,
        skalDistribuereVedtaksbrev = false,
        skalJournalføreNotat = false,
        beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
            skalJournalføreNotat = null,
            skalJournalføreVedtaksbrev = null,
            skalDistribuereVedtaksbrev = null,
        ),
        prioritering = prioritering,
        ventestatus = Ventestatus(),
        klagebehandling = klagebehandling,
        erAkkumulator = erAkkumulator,
    )
}

/**
 * Bygger behandlingen av siste meldeperiode i kjeden, knyttet til de ubehandlede meldekortene fra bruker på kjeden, se [ubehandledeBrukersMeldekort].
 * Kjeden er en korrigering dersom den har en behandling fra før som ikke er avbrutt.
 */
fun Sak.nyMeldeperiodebehandling(
    kjedeId: MeldeperiodeKjedeId,
    meldekortbehandlingId: MeldekortId,
): Meldeperiodebehandling {
    val type = if (this.meldekortbehandlinger.hentIkkeAvbrutteBehandlingerForKjede(kjedeId).isEmpty()) {
        MeldeperiodebehandlingType.FØRSTE_BEHANDLING
    } else {
        MeldeperiodebehandlingType.KORRIGERING
    }

    return this.meldeperiodeKjeder.hentSisteMeldeperiodeForKjedeId(kjedeId).tilMeldeperiodebehandling(
        type = type,
        meldekortbehandlingId = meldekortbehandlingId,
        brukersMeldekort = this.ubehandledeBrukersMeldekort(kjedeId),
    )
}
