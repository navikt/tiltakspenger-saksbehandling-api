package no.nav.tiltakspenger.saksbehandling.objectmothers

import arrow.core.NonEmptyList
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.HendelseVersjon
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.IkkeTomPeriodisering
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TiltakstypeSomGirRett
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.DEFAULT_DAGER_MED_TILTAKSPENGER_FOR_PERIODE
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningId
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningKilde
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregning
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Deltatt.DeltattMedLønnITiltaket
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Deltatt.DeltattUtenLønnITiltaket
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Syk.SykBruker
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Syk.SyktBarn
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværAnnet
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværGodkjentAvNav
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.Fravær.Velferd.FraværSterkeVelferdsgrunnerEllerJobbintervju
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeBesvart
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeDeltatt
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeRettTilTiltakspenger
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningerVedtatt
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær
import no.nav.tiltakspenger.saksbehandling.beregning.beregnMeldekort
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.Avbrutt
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.felles.MeldekortbehandlingBeslutterEndringer
import no.nav.tiltakspenger.saksbehandling.felles.Ventestatus
import no.nav.tiltakspenger.saksbehandling.felles.erHelg
import no.nav.tiltakspenger.saksbehandling.fixedClock
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostIdGeneratorSerial
import no.nav.tiltakspenger.saksbehandling.klage.domene.Klagevedtaksliste
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDagStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort.BrukersMeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.InnmeldtStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.LagreBrukersMeldekortKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingAvbrutt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingManuell
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldeperiodebehandlingType
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.oppdater.OppdaterMeldekortbehandlingKommando.OppdatertMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.ta.taMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.SendMeldekortbehandlingTilBeslutterKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtak
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.Meldekortvedtaksliste
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortvedtak.opprettVedtak
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.MeldekortDagStatusDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdaterMeldekortdagDTO
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.OppdaterMeldekortbehandlingDTO.OppdatertMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simulering
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtaksliste
import no.nav.tiltakspenger.saksbehandling.vedtak.Vedtaksliste
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

interface MeldekortMother : MotherOfAllMothers {
    @Suppress("unused")
    fun meldekortUnderBehandling(
        id: MeldekortId = MeldekortId.random(),
        sakId: SakId = SakId.random(),
        clock: Clock = fixedClock,
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        periode: Periode = Periode(6.januar(2025), 19.januar(2025)),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(periode),
        saksbehandler: String? = "saksbehandler",
        beslutter: String? = null,
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        status: MeldekortbehandlingStatus = MeldekortbehandlingStatus.UNDER_BEHANDLING,
        navkontor: Navkontor = ObjectMother.navkontor(),
        opprettet: LocalDateTime = nå(clock),
        antallDagerForPeriode: Int = 10,
        meldeperiode: Meldeperiode = meldeperiode(
            periode = periode,
            kjedeId = kjedeId,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            antallDagerForPeriode = antallDagerForPeriode,
        ),
        type: MeldeperiodebehandlingType = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
        attesteringer: Attesteringer = Attesteringer.empty(),
        dager: UtfyltMeldeperiode = genererMeldekortdagerFraMeldeperiode(meldeperiode),
        sistEndret: LocalDateTime = opprettet,
        skalJournalføreVedtaksbrev: Boolean = false,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
        ventestatus: Ventestatus = Ventestatus(),
        erAkkumulator: Boolean = false,
    ): MeldekortUnderBehandling {
        return MeldekortUnderBehandling(
            id = id,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            navkontor = navkontor,
            saksbehandler = saksbehandler,
            beslutter = beslutter,
            attesteringer = attesteringer,
            begrunnelse = null,
            sendtTilBeslutning = null,
            simulering = null,
            status = status,
            sistEndret = sistEndret,
            fritekstTilVedtaksbrev = null,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
                skalJournalføreVedtaksbrev = null,
                skalDistribuereVedtaksbrev = null,
            ),
            prioritering = prioritering,
            meldeperioder = Meldeperiodebehandlinger(
                meldeperiode = dager,
                beregning = null,
                brukersMeldekort = emptyList(),
                type = type,
                meldekortbehandlingId = id,
            ),
            utbetalingskontroll = null,
            ventestatus = ventestatus,
            klagebehandling = null,
            erAkkumulator = erAkkumulator,
        )
    }

    fun meldekortbehandlingAvbrutt(
        id: MeldekortId = MeldekortId.random(),
        sakId: SakId = SakId.random(),
        clock: Clock = fixedClock,
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        periode: Periode = Periode(6.januar(2025), 19.januar(2025)),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(periode),
        opprettet: LocalDateTime = nå(clock),
        avbruttTidspunkt: LocalDateTime = nå(clock),
        saksbehandler: String? = ObjectMother.saksbehandler().navIdent,
        avbruttAv: String = saksbehandler ?: ObjectMother.saksbehandler().navIdent,
        avbruttBegrunnelse: String = "Avbryter behandlingen",
        navkontor: Navkontor = ObjectMother.navkontor(),
        meldeperiode: Meldeperiode = meldeperiode(
            periode = periode,
            kjedeId = kjedeId,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            antallDagerForPeriode = 10,
        ),
        type: MeldeperiodebehandlingType = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
        attesteringer: Attesteringer = Attesteringer.empty(),
        begrunnelse: Begrunnelse? = null,
        simulering: Simulering? = null,
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
        ventestatus: Ventestatus = Ventestatus(),
    ): MeldekortbehandlingAvbrutt {
        return MeldekortbehandlingAvbrutt(
            id = id,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            simulering = simulering,
            saksbehandler = saksbehandler,
            navkontor = navkontor,
            begrunnelse = begrunnelse,
            attesteringer = attesteringer,
            avbrutt = Avbrutt(
                tidspunkt = avbruttTidspunkt,
                saksbehandler = avbruttAv,
                begrunnelse = avbruttBegrunnelse.toNonBlankString(),
            ),
            sistEndret = avbruttTidspunkt,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
                skalJournalføreVedtaksbrev = null,
                skalDistribuereVedtaksbrev = null,
            ),
            prioritering = prioritering,
            meldeperioder = Meldeperiodebehandlinger(
                meldeperiode = genererMeldekortdagerFraMeldeperiode(meldeperiode),
                beregning = null,
                brukersMeldekort = emptyList(),
                type = type,
                meldekortbehandlingId = id,
            ),
            ventestatus = ventestatus,
            klagebehandling = null,
            erAkkumulator = false,
        )
    }

    fun meldekortBehandletManuelt(
        clock: Clock = this.clock,
        id: MeldekortId = MeldekortId.random(),
        sakId: SakId = SakId.random(),
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        periode: Periode = Periode(6.januar(2025), 19.januar(2025)),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(periode),
        opprettet: LocalDateTime = nå(clock),
        antallDagerForPeriode: Int = 10,
        meldeperiode: Meldeperiode = meldeperiode(
            periode = periode,
            kjedeId = kjedeId,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            antallDagerForPeriode = antallDagerForPeriode,
        ),
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
        meldekortperiodeBeregning: Beregning =
            meldekortBeregning(
                meldekortId = id,
                startDato = meldeperiode.periode.fraOgMed,
                barnetilleggsPerioder = barnetilleggsPerioder,
            ),
        dager: UtfyltMeldeperiode = genererMeldekortdagerFraMeldeperiode(meldeperiode),
        saksbehandler: String = "saksbehandler",
        beslutter: String? = "beslutter",
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        status: MeldekortbehandlingStatus = MeldekortbehandlingStatus.GODKJENT,
        iverksattTidspunkt: LocalDateTime? = nå(clock),
        navkontor: Navkontor = ObjectMother.navkontor(),
        sendtTilBeslutning: LocalDateTime = nå(clock),
        erFørsteBehandlingForPerioden: Boolean = true,
        type: MeldeperiodebehandlingType = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
        attesteringer: Attesteringer = Attesteringer.empty(),
        begrunnelse: Begrunnelse? = null,
        simulering: Simulering? = null,
        sistEndret: LocalDateTime = iverksattTidspunkt ?: sendtTilBeslutning,
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
    ): MeldekortbehandlingManuell {
        return MeldekortbehandlingManuell(
            id = id,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            simulering = simulering,
            saksbehandler = saksbehandler,
            sendtTilBeslutning = sendtTilBeslutning,
            beslutter = beslutter,
            status = status,
            iverksattTidspunkt = iverksattTidspunkt,
            navkontor = navkontor,
            begrunnelse = begrunnelse,
            attesteringer = attesteringer,
            sistEndret = sistEndret,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                skalJournalføreNotat = null,
                skalJournalføreVedtaksbrev = null,
                skalDistribuereVedtaksbrev = null,
            ),
            prioritering = prioritering,
            meldeperioder = Meldeperiodebehandlinger(
                meldeperiode = dager,
                beregning = meldekortperiodeBeregning,
                brukersMeldekort = emptyList(),
                type = type,
                meldekortbehandlingId = id,
            ),
            utbetalingskontroll = null,
            ventestatus = Ventestatus(),
            klagebehandling = null,
            erAkkumulator = false,
        )
    }

    fun meldekortBehandletAutomatisk(
        id: MeldekortId = MeldekortId.random(),
        sakId: SakId = SakId.random(),
        clock: Clock = fixedClock,
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        opprettet: LocalDateTime = nå(clock),
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        navkontor: Navkontor = ObjectMother.navkontor(),
        meldeperiode: Meldeperiode = meldeperiode(
            periode = Periode(6.januar(2025), 19.januar(2025)),
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            antallDagerForPeriode = 10,
        ),
        type: MeldeperiodebehandlingType = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
        brukersMeldekort: BrukersMeldekort = brukersMeldekort(
            sakId = sakId,
            meldeperiode = meldeperiode,
            behandlesAutomatisk = true,
            mottatt = nå(clock),
        ),
        beregning: Beregning = brukersMeldekort.tilMeldekortBeregning(
            meldekortbehandlingId = id,
            barnetilleggsPerioder = barnetilleggsPerioder,
        ),
        simulering: Simulering? = null,
        sistEndret: LocalDateTime = opprettet,
    ): MeldekortBehandletAutomatisk {
        return MeldekortBehandletAutomatisk(
            id = id,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            navkontor = navkontor,
            status = MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET,
            simulering = simulering,
            sistEndret = sistEndret,
            meldeperioder = Meldeperiodebehandlinger(
                meldeperiode = brukersMeldekort.tilUtfyltMeldeperiode(),
                beregning = beregning,
                brukersMeldekort = listOf(brukersMeldekort),
                type = type,
                meldekortbehandlingId = id,
            ),
        )
    }

    fun Sak.leggTilMeldekortBehandletAutomatisk(
        periode: Periode,
        clock: Clock = this@MeldekortMother.clock,
        opprettet: LocalDateTime = nå(clock),
        navkontor: Navkontor = ObjectMother.navkontor(),
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        brukersMeldekort: BrukersMeldekort = brukersMeldekort(
            sakId = id,
            meldeperiode = meldeperiodeKjeder.hentMeldeperiode(periode)!!,
            behandlesAutomatisk = true,
            mottatt = nå(clock),
        ),
    ): Pair<Sak, MeldekortBehandletAutomatisk> {
        val meldekortbehandling = meldekortBehandletAutomatisk(
            clock = clock,
            sakId = id,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            barnetilleggsPerioder = barnetilleggsperioder,
            navkontor = navkontor,
            meldeperiode = meldeperiodeKjeder.hentMeldeperiode(periode)!!,
            brukersMeldekort = brukersMeldekort,
            tiltakstype = tiltakstype,
        )
        val vedtak = meldekortbehandling.opprettVedtak(
            forrigeUtbetaling = utbetalinger.lastOrNull(),
            clock = clock,
        )

        return this.copy(
            behandlinger = behandlinger.leggTilMeldekortBehandletAutomatisk(meldekortbehandling),
            vedtaksliste = vedtaksliste.leggTilMeldekortvedtak(vedtak),
        ) to meldekortbehandling
    }

    fun BrukersMeldekort.tilMeldekortBeregning(
        meldekortbehandlingId: MeldekortId = MeldekortId.random(),
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
        reduksjon: ReduksjonAvYtelsePåGrunnAvFravær = ReduksjonAvYtelsePåGrunnAvFravær.IngenReduksjon,
        clock: Clock = fixedClock,
        beregningstidspunkt: LocalDateTime = nå(clock),
    ): Beregning {
        return Beregning(
            nonEmptyListOf(
                MeldeperiodeBeregning(
                    id = BeregningId.random(),
                    kjedeId = kjedeId,
                    meldekortId = meldekortbehandlingId,
                    beregningKilde = BeregningKilde.BeregningKildeMeldekort(meldekortbehandlingId),
                    dager = tilUtfyltMeldeperiode().map {
                        val dato = it.dato
                        val antallBarn: AntallBarn by lazy {
                            barnetilleggsPerioder?.hentVerdiForDag(dato) ?: AntallBarn.ZERO
                        }

                        when (it.status) {
                            MeldekortDagStatus.DELTATT_UTEN_LØNN_I_TILTAKET -> DeltattUtenLønnITiltaket.create(
                                dato,
                                tiltakstype,
                                antallBarn,
                            )

                            MeldekortDagStatus.DELTATT_MED_LØNN_I_TILTAKET -> DeltattMedLønnITiltaket.create(
                                dato,
                                tiltakstype,
                                antallBarn,
                            )

                            MeldekortDagStatus.FRAVÆR_SYK -> SykBruker.create(dato, reduksjon, tiltakstype, antallBarn)

                            MeldekortDagStatus.FRAVÆR_SYKT_BARN -> SyktBarn.create(
                                dato,
                                reduksjon,
                                tiltakstype,
                                antallBarn,
                            )

                            MeldekortDagStatus.FRAVÆR_GODKJENT_AV_NAV -> FraværGodkjentAvNav.create(
                                dato,
                                tiltakstype,
                                antallBarn,
                            )

                            MeldekortDagStatus.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU -> FraværSterkeVelferdsgrunnerEllerJobbintervju.create(
                                dato,
                                tiltakstype,
                                antallBarn,
                            )

                            MeldekortDagStatus.FRAVÆR_ANNET -> FraværAnnet.create(dato, tiltakstype, antallBarn)

                            MeldekortDagStatus.IKKE_BESVART -> IkkeBesvart.create(dato, tiltakstype, antallBarn)

                            MeldekortDagStatus.IKKE_TILTAKSDAG -> IkkeDeltatt.create(dato, tiltakstype, antallBarn)

                            MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER -> IkkeRettTilTiltakspenger(dato)
                        }
                    }.toNonEmptyListOrNull()!!,
                ),
            ),
            beregningstidspunkt = beregningstidspunkt,
        )
    }

    /**
     * @param startDato Må starte på en mandag.
     */
    fun meldekortBeregning(
        startDato: LocalDate = LocalDate.of(2023, 1, 2),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(
            Periode(startDato, startDato.plusDays(13)),
        ),
        meldekortId: MeldekortId = MeldekortId.random(),
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        maksDagerMedTiltakspengerForPeriode: Int = DEFAULT_DAGER_MED_TILTAKSPENGER_FOR_PERIODE,
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
        beregningDager: NonEmptyList<MeldeperiodeBeregningDag> = maksAntallDeltattTiltaksdagerIMeldekortperiode(
            startDato,
            meldekortId,
            tiltakstype,
            barnetilleggsPerioder,
        ),
        clock: Clock = fixedClock,
        beregningstidspunkt: LocalDateTime = nå(clock),
    ): Beregning {
        return Beregning(
            nonEmptyListOf(
                MeldeperiodeBeregning(
                    id = BeregningId.random(),
                    kjedeId = kjedeId,
                    meldekortId = meldekortId,
                    beregningKilde = BeregningKilde.BeregningKildeMeldekort(meldekortId),
                    dager = beregningDager,
                ),
            ),
            beregningstidspunkt = beregningstidspunkt,
        )
    }

    fun maksAntallDeltattTiltaksdagerIMeldekortperiode(
        startDato: LocalDate,
        meldekortId: MeldekortId,
        tiltakstype: TiltakstypeSomGirRett,
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
    ): NonEmptyList<MeldeperiodeBeregningDag> {
        return (
            tiltaksdager(
                startDato = startDato,
                meldekortId = meldekortId,
                tiltakstype = tiltakstype,
                barnetilleggsPerioder = barnetilleggsPerioder,
            ) +
                ikkeTiltaksdager(startDato.plusDays(5), meldekortId, 2, tiltakstype) +
                tiltaksdager(
                    startDato.plusDays(7),
                    meldekortId,
                    tiltakstype,
                    barnetilleggsPerioder = barnetilleggsPerioder,
                ) +
                ikkeTiltaksdager(startDato.plusDays(12), meldekortId, 2, tiltakstype)
            ).toNonEmptyListOrNull()!!
    }

    fun tiltaksdager(
        startDato: LocalDate,
        meldekortId: MeldekortId,
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        antallDager: Int = 5,
        barnetilleggsPerioder: Periodisering<AntallBarn>? = null,
    ): NonEmptyList<DeltattUtenLønnITiltaket> {
        require(antallDager in 1..5) {
            "Antall sammenhengende dager vil aldri være mer mindre enn 1 eller mer enn 5, men var $antallDager"
        }
        return List(antallDager) { index ->
            val dato = startDato.plusDays(index.toLong())
            DeltattUtenLønnITiltaket.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = barnetilleggsPerioder?.hentVerdiForDag(dato) ?: AntallBarn.ZERO,
            )
        }.toNonEmptyListOrNull()!!
    }

    fun tiltaksdagerMedLønn(
        startDato: LocalDate,
        meldekortId: MeldekortId,
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        antallDager: Int = 5,
        barnetilleggsPerioder: Periodisering<AntallBarn> = Periodisering.empty(),
    ): NonEmptyList<DeltattMedLønnITiltaket> {
        require(antallDager in 1..5) {
            "Antall sammenhengende dager vil aldri være mer mindre enn 1 eller mer enn 5, men var $antallDager"
        }
        return List(antallDager) { index ->
            val dato = startDato.plusDays(index.toLong())
            DeltattMedLønnITiltaket.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = barnetilleggsPerioder.hentVerdiForDag(dato) ?: AntallBarn.ZERO,
            )
        }.toNonEmptyListOrNull()!!
    }

    fun ikkeTiltaksdager(
        startDato: LocalDate,
        meldekortId: MeldekortId,
        antallDager: Int = 2,
        tiltakstype: TiltakstypeSomGirRett = TiltakstypeSomGirRett.GRUPPE_AMO,
        barnetilleggsPerioder: Periodisering<AntallBarn> = Periodisering.empty(),
    ): NonEmptyList<IkkeDeltatt> {
        require(antallDager in 1..5) {
            "Antall sammenhengende dager vil aldri være mer mindre enn 1 eller mer enn 5, men var $antallDager"
        }
        return List(antallDager) { index ->
            val dato = startDato.plusDays(index.toLong())
            IkkeDeltatt.create(
                dato = dato,
                tiltakstype = tiltakstype,
                antallBarn = barnetilleggsPerioder.hentVerdiForDag(dato) ?: AntallBarn.ZERO,
            )
        }.toNonEmptyListOrNull()!!
    }

    fun ikkeRettDager(
        startDato: LocalDate,
        meldekortId: MeldekortId,
        antallDager: Int = 2,
    ): NonEmptyList<IkkeRettTilTiltakspenger> {
        require(antallDager in 1..14) {
            "Antall sammenhengende dager i en meldeperiode vil aldri være mer mindre enn 1 eller mer enn 14, men var $antallDager"
        }
        return List(antallDager) { index ->
            val dato = startDato.plusDays(index.toLong())
            IkkeRettTilTiltakspenger(dato = dato)
        }.toNonEmptyListOrNull()!!
    }

    suspend fun beregnMeldekortperioder(
        clock: Clock = TikkendeKlokke(),
        vedtaksperiode: Periode,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        beslutter: Saksbehandler = ObjectMother.beslutter(),
        sakId: SakId = SakId.random(),
        fnr: Fnr = Fnr.random(),
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        meldeperioder: NonEmptyList<NonEmptyList<OppdatertMeldeperiode.OppdatertDag>>,
        navkontor: Navkontor = ObjectMother.navkontor(),
        barnetilleggsPerioder: Periodisering<AntallBarn> = Periodisering.empty(),
        begrunnelse: Begrunnelse? = null,
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
    ): Meldekortbehandlinger {
        val kommandoer = meldeperioder.map { meldeperiode ->
            OppdaterMeldekortbehandlingKommando(
                sakId = sakId,
                meldekortId = MeldekortId.random(),
                saksbehandler = saksbehandler,
                meldeperioder = nonEmptyListOf(
                    OppdatertMeldeperiode(
                        dager = meldeperiode,
                        kjedeId = MeldeperiodeKjedeId.fraPeriode(
                            Periode(meldeperiode.first().dag, meldeperiode.last().dag),
                        ),
                    ),
                ),
                correlationId = CorrelationId.generate(),
                begrunnelse = begrunnelse,
                fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
                skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                skalJournalføreNotat = skalJournalføreNotat,
                prioritering = prioritering,
                sistEndret = null,
            )
        }

        val opprettet = nå(clock)

        return kommandoer.drop(1).foldIndexed(
            førsteBeregnetMeldekort(
                clock = clock,
                vedtaksperiode = vedtaksperiode,
                meldekortId = kommandoer.first().meldekortId,
                sakId = sakId,
                fnr = fnr,
                saksnummer = saksnummer,
                kommando = kommandoer.first(),
                kjedeId = MeldeperiodeKjedeId.fraPeriode(kommandoer.first().periode!!),
                beslutter = beslutter,
                opprettet = opprettet,
            ).first,
        ) { index, meldekortperioder, kommando ->
            meldekortperioder.beregnNesteMeldekort(
                clock = clock,
                kommando = kommando,
                fnr = fnr,
                saksnummer = saksnummer,
                vedtaksperiode = vedtaksperiode,
                barnetilleggsPerioder = barnetilleggsPerioder,
                beslutter = beslutter,
                opprettet = opprettet.plusMinutes(1 + index.toLong()),
            )
        }
    }

    suspend fun førsteBeregnetMeldekort(
        kommando: OppdaterMeldekortbehandlingKommando,
        vedtaksperiode: Periode,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
        meldekortId: MeldekortId,
        sakId: SakId,
        clock: Clock = TikkendeKlokke(),
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        opprettet: LocalDateTime = nå(clock),
        status: MeldekortbehandlingStatus = MeldekortbehandlingStatus.UNDER_BEHANDLING,
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(kommando.periode!!),
        navkontor: Navkontor = ObjectMother.navkontor(),
        barnetilleggsPerioder: Periodisering<AntallBarn> = Periodisering.empty(),
        girRett: Map<LocalDate, Boolean> = kommando.meldeperioder.flatMap { it.dager }
            .map { it.dag to it.status.girRett() }.toMap(),
        antallDagerForPeriode: Int = girRett.count { it.value },
        begrunnelse: Begrunnelse? = null,
        attesteringer: Attesteringer = Attesteringer.empty(),
        beslutter: Saksbehandler = ObjectMother.beslutter(),
        simulering: Simulering? = null,
        sistEndret: LocalDateTime = opprettet,
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
    ): Pair<Meldekortbehandlinger, MeldekortbehandlingManuell> {
        val meldeperiode = meldeperiode(
            clock = clock,
            periode = kommando.periode!!,
            kjedeId = kjedeId,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            girRett = girRett,
            antallDagerForPeriode = antallDagerForPeriode,
        )

        val dager = kommando.meldeperioder.first().tilUtfyltMeldeperiode(meldeperiode)
        val meldekortbehandlinger = Meldekortbehandlinger(
            verdi = nonEmptyListOf(
                MeldekortUnderBehandling(
                    id = meldekortId,
                    sakId = sakId,
                    saksnummer = saksnummer,
                    fnr = fnr,
                    opprettet = opprettet,
                    navkontor = navkontor,
                    saksbehandler = kommando.saksbehandler.navIdent,
                    beslutter = null,
                    begrunnelse = begrunnelse,
                    attesteringer = attesteringer,
                    sendtTilBeslutning = null,
                    simulering = simulering,
                    status = status,
                    sistEndret = sistEndret,
                    fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
                    skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                    skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                    skalJournalføreNotat = skalJournalføreNotat,
                    beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                        skalJournalføreNotat = null,
                        skalJournalføreVedtaksbrev = null,
                        skalDistribuereVedtaksbrev = null,
                    ),
                    prioritering = prioritering,
                    meldeperioder = Meldeperiodebehandlinger(
                        meldeperiode = dager,
                        beregning = null,
                        brukersMeldekort = emptyList(),
                        type = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
                        meldekortbehandlingId = meldekortId,
                    ),
                    utbetalingskontroll = null,
                    ventestatus = Ventestatus(),
                    klagebehandling = null,
                    erAkkumulator = false,
                ),
            ),
        )

        val meldekortvedtaksliste = meldekortbehandlinger.tilMeldekortvedtaksliste(clock)

        val meldekortUnderBehandling =
            meldekortbehandlinger.hentMeldekortbehandling(meldekortId) as MeldekortUnderBehandling

        val oppdatertePerioder = Meldeperiodebehandlinger(
            meldeperioder = kommando.meldeperioder.map {
                Meldeperiodebehandling(
                    dager = it.tilUtfyltMeldeperiode(meldeperiode),
                    brukersMeldekort = emptyList(),
                    type = MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
                    meldekortbehandlingId = meldekortId,
                )
            }.toNonEmptyListOrNull()!!,
            beregning = Beregning(
                beregninger = beregnMeldekort(
                    meldekortIdSomBeregnes = meldekortId,
                    meldeperioderSomBeregnes = kommando.meldeperioder.map { it.tilUtfyltMeldeperiode(meldeperiode) }.toNonEmptyListOrNull()!!,
                    barnetilleggsPerioder = barnetilleggsPerioder,
                    hentInnvilgelse = innvilgelsesperioder::hentVerdiForDag,
                    gjeldendeBeregninger = meldekortvedtaksliste.tilMeldeperiodeBeregninger(),
                    meldeperiodebehandlingerTidslinje = meldekortvedtaksliste.meldeperiodebehandlingTidslinje,
                ),
                beregningstidspunkt = nå(clock),
            ),
        )

        val (oppdatertMeldekort, _) = meldekortUnderBehandling.oppdater(
            kommando = kommando,
            oppdatertePerioder = oppdatertePerioder,
            simuler = {
                ObjectMother.simuleringMedMetadata(
                    simulering = ObjectMother.simulering(
                        periode = it.periode!!,
                        meldeperiodeKjedeId = it.meldeperioder!!.first().kjedeId,
                        meldeperiode = it.meldeperioder!!.first().meldeperiode,
                        clock = clock,
                    ),
                    originalJson = "{}",
                ).right()
            },
            clock = clock,
        ).getOrFail()

        val oppdatertMeldekortbehandlinger = meldekortbehandlinger.oppdaterMeldekortbehandling(oppdatertMeldekort)

        return oppdatertMeldekortbehandlinger.sendTilBeslutter(
            kommando = kommando.tilSendMeldekortTilBeslutterKommando(),
            clock = clock,
        )
            .map { (meldekortbehandlinger, meldekort) ->
                val tildeltMeldekort =
                    meldekort.taMeldekortbehandling(beslutter, clock).getOrFail() as MeldekortbehandlingManuell
                val (iverksattMeldekort) = tildeltMeldekort.iverksettMeldekort(beslutter, clock, CorrelationId.generate()).getOrFail()
                val oppdaterteBehandlinger = meldekortbehandlinger.oppdaterMeldekortbehandling(iverksattMeldekort)
                Pair(oppdaterteBehandlinger, iverksattMeldekort)
            }
            .getOrFail()
    }

    suspend fun Meldekortbehandlinger.beregnNesteMeldekort(
        kommando: OppdaterMeldekortbehandlingKommando,
        vedtaksperiode: Periode,
        fnr: Fnr,
        clock: Clock = TikkendeKlokke(),
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(kommando.periode!!),
        navkontor: Navkontor = ObjectMother.navkontor(),
        opprettet: LocalDateTime = nå(clock),
        barnetilleggsPerioder: Periodisering<AntallBarn>,
        status: MeldekortbehandlingStatus = MeldekortbehandlingStatus.UNDER_BEHANDLING,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
        girRett: Map<LocalDate, Boolean> = kommando.meldeperioder.flatMap { it.dager }
            .map { it.dag to it.status.girRett() }.toMap(),
        antallDagerForPeriode: Int = girRett.count { it.value },
        attesteringer: Attesteringer = Attesteringer.empty(),
        beslutter: Saksbehandler = ObjectMother.beslutter(),
        sistEndret: LocalDateTime = opprettet,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
    ): Meldekortbehandlinger {
        val meldekortId = kommando.meldekortId
        val sakId = kommando.sakId
        val meldeperiode = meldeperiode(
            clock = clock,
            periode = kommando.periode!!,
            kjedeId = kjedeId,
            sakId = sakId,
            saksnummer = saksnummer,
            fnr = fnr,
            opprettet = opprettet,
            girRett = girRett,
            antallDagerForPeriode = antallDagerForPeriode,
        )

        val dager = kommando.meldeperioder.first().tilUtfyltMeldeperiode(meldeperiode)

        val type = if (this.hentIkkeAvbrutteBehandlingerForKjede(kjedeId).isEmpty()) {
            MeldeperiodebehandlingType.FØRSTE_BEHANDLING
        } else {
            MeldeperiodebehandlingType.KORRIGERING
        }

        val meldekortbehandlinger = this.leggTil(
            MeldekortUnderBehandling(
                id = meldekortId,
                sakId = sakId,
                saksnummer = saksnummer,
                fnr = fnr,
                opprettet = opprettet,
                navkontor = navkontor,
                saksbehandler = kommando.saksbehandler.navIdent,
                beslutter = null,
                begrunnelse = null,
                attesteringer = attesteringer,
                sendtTilBeslutning = null,
                simulering = null,
                status = status,
                sistEndret = sistEndret,
                fritekstTilVedtaksbrev = null,
                skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                skalJournalføreNotat = skalJournalføreNotat,
                beslutterEndringer = MeldekortbehandlingBeslutterEndringer(
                    skalJournalføreNotat = null,
                    skalJournalføreVedtaksbrev = null,
                    skalDistribuereVedtaksbrev = null,
                ),
                prioritering = prioritering,
                meldeperioder = Meldeperiodebehandlinger(
                    meldeperiode = dager,
                    beregning = null,
                    brukersMeldekort = emptyList(),
                    type = type,
                    meldekortbehandlingId = meldekortId,
                ),
                utbetalingskontroll = null,
                ventestatus = Ventestatus(),
                klagebehandling = null,
                erAkkumulator = false,
            ),
        )

        val meldekortvedtaksliste = meldekortbehandlinger.tilMeldekortvedtaksliste(clock)

        val meldekortUnderBehandling =
            meldekortbehandlinger.hentMeldekortbehandling(meldekortId) as MeldekortUnderBehandling

        val oppdatertePerioder = Meldeperiodebehandlinger(
            meldeperioder = kommando.meldeperioder.map {
                Meldeperiodebehandling(
                    dager = it.tilUtfyltMeldeperiode(meldeperiode),
                    brukersMeldekort = emptyList(),
                    type = type,
                    meldekortbehandlingId = meldekortId,
                )
            }.toNonEmptyListOrNull()!!,
            beregning = Beregning(
                beregninger = beregnMeldekort(
                    meldekortIdSomBeregnes = meldekortId,
                    meldeperioderSomBeregnes = kommando.meldeperioder.map { it.tilUtfyltMeldeperiode(meldeperiode) }.toNonEmptyListOrNull()!!,
                    barnetilleggsPerioder = barnetilleggsPerioder,
                    hentInnvilgelse = innvilgelsesperioder::hentVerdiForDag,
                    gjeldendeBeregninger = meldekortvedtaksliste.tilMeldeperiodeBeregninger(),
                    meldeperiodebehandlingerTidslinje = meldekortvedtaksliste.meldeperiodebehandlingTidslinje,
                ),
                beregningstidspunkt = nå(clock),
            ),
        )

        val (oppdatertMeldekort, _) = meldekortUnderBehandling.oppdater(
            kommando = kommando,
            oppdatertePerioder = oppdatertePerioder,
            simuler = {
                ObjectMother.simuleringMedMetadata(
                    simulering = ObjectMother.simulering(
                        periode = it.periode!!,
                        meldeperiodeKjedeId = it.meldeperioder!!.first().kjedeId,
                        meldeperiode = it.meldeperioder!!.first().meldeperiode,
                        clock = clock,
                    ),
                    originalJson = "{}",
                ).right()
            },
            clock = clock,
        ).getOrFail()

        val oppdatertMeldekortbehandlinger = meldekortbehandlinger.oppdaterMeldekortbehandling(oppdatertMeldekort)

        return oppdatertMeldekortbehandlinger.sendTilBeslutter(
            kommando = kommando.tilSendMeldekortTilBeslutterKommando(),
            clock,
        ).map { (meldekortbehandlinger, meldekort) ->
            val tildeltMeldekort =
                meldekort.taMeldekortbehandling(beslutter, clock).getOrFail() as MeldekortbehandlingManuell
            val (iverksattMeldekort) = tildeltMeldekort.iverksettMeldekort(beslutter, clock, CorrelationId.generate()).getOrFail()
            val oppdaterteBehandlinger = meldekortbehandlinger.oppdaterMeldekortbehandling(iverksattMeldekort)
            Pair(oppdaterteBehandlinger, iverksattMeldekort)
        }.getOrFail().first
    }

    fun meldeperiode(
        id: MeldeperiodeId = MeldeperiodeId.random(),
        periode: Periode = Periode(6.januar(2025), 19.januar(2025)),
        kjedeId: MeldeperiodeKjedeId = MeldeperiodeKjedeId.fraPeriode(periode),
        sakId: SakId = SakId.random(),
        versjon: HendelseVersjon = HendelseVersjon.ny(),
        clock: Clock = fixedClock,
        saksnummer: Saksnummer = ObjectMother.nesteSaksnummer(),
        fnr: Fnr = Fnr.random(),
        opprettet: LocalDateTime = nå(clock),
        antallDagerForPeriode: Int = 10,
        girRettIHelg: Boolean = false,
        girRett: Map<LocalDate, Boolean> = buildMap {
            val perUke = ceil(antallDagerForPeriode / 2.0).toInt()
            val helg = 7 - perUke
            (0 until perUke).forEach { day ->
                put(periode.fraOgMed.plusDays(day.toLong()), true)
            }
            (perUke until 7).forEach { day ->
                put(periode.fraOgMed.plusDays(day.toLong()), girRettIHelg)
            }
            (7 until 14).forEach { day ->
                put(periode.fraOgMed.plusDays(day.toLong()), true)
            }
            ((14 - helg) until 14).forEach { day ->
                put(periode.fraOgMed.plusDays(day.toLong()), girRettIHelg)
            }
        },
        rammevedtak: IkkeTomPeriodisering<VedtakId> = SammenhengendePeriodisering(VedtakId.random(), periode),
    ): Meldeperiode = Meldeperiode(
        kjedeId = kjedeId,
        id = id,
        versjon = versjon,
        sakId = sakId,
        saksnummer = saksnummer,
        fnr = fnr,
        opprettet = opprettet,
        periode = periode,
        maksAntallDagerForMeldeperiode = antallDagerForPeriode,
        girRett = girRett,
        rammevedtak = rammevedtak,
    )

    /** @param meldeperiode Hvis denne sendes inn, bør [sakId] og [mottatt] også sendes inn. */
    @Suppress("unused")
    fun brukersMeldekort(
        id: MeldekortId = MeldekortId.random(),
        clock: Clock = this.clock,
        mottatt: LocalDateTime = nå(clock),
        sakId: SakId = SakId.random(),
        meldeperiode: Meldeperiode = meldeperiode(
            sakId = sakId,
            // Meldeperioden kommer før innsendingen.
            opprettet = mottatt.minus(1, ChronoUnit.MILLIS),
        ),
        dager: List<BrukersMeldekortDag> = meldeperiode.girRett.entries.map { (dato, girRett) ->
            BrukersMeldekortDag(
                status = if (dato.erHelg() || !girRett) InnmeldtStatus.IKKE_BESVART else InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET,
                dato = dato,
            )
        },
        behandlesAutomatisk: Boolean = false,
        behandletAutomatiskStatus: MeldekortBehandletAutomatiskStatus =
            if (behandlesAutomatisk) {
                MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING
            } else {
                MeldekortBehandletAutomatiskStatus.SKAL_IKKE_BEHANDLES_AUTOMATISK
            },
        behandletAutomatiskForsøkshistorikk: Forsøkshistorikk = Forsøkshistorikk.opprett(clock = clock),
        prioritering: Prioritering? = null,
        behandlingId: MeldekortId? = null,
    ): BrukersMeldekort {
        return BrukersMeldekort(
            id = id,
            mottatt = mottatt,
            meldeperiode = meldeperiode,
            sakId = sakId,
            dager = dager,
            journalpostId = JournalpostIdGeneratorSerial().generer(),
            behandlesAutomatisk = behandlesAutomatisk,
            behandletAutomatiskStatus = behandletAutomatiskStatus,
            behandletAutomatiskForsøkshistorikk = behandletAutomatiskForsøkshistorikk,
            prioritering = prioritering,
            behandlingId = behandlingId,
        )
    }

    fun lagreBrukersMeldekortKommando(
        id: MeldekortId = MeldekortId.random(),
        mottatt: LocalDateTime = nå(clock),
        sakId: SakId = SakId.random(),
        meldeperiodeId: MeldeperiodeId = MeldeperiodeId.random(),
        periode: Periode,
        dager: List<BrukersMeldekortDag> = buildList {
            val dagerFraPeriode = periode.tilDager()
            require(dagerFraPeriode.size == 14)
            addAll(dagerFraPeriode.take(5).map { BrukersMeldekortDag(InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET, it) })
            addAll(dagerFraPeriode.subList(5, 7).map { BrukersMeldekortDag(InnmeldtStatus.IKKE_BESVART, it) })
            addAll(
                dagerFraPeriode.subList(7, 12)
                    .map { BrukersMeldekortDag(InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET, it) },
            )
            addAll(dagerFraPeriode.subList(12, 14).map { BrukersMeldekortDag(InnmeldtStatus.IKKE_BESVART, it) })
        },
    ): LagreBrukersMeldekortKommando {
        return LagreBrukersMeldekortKommando(
            id = id,
            mottatt = mottatt,
            meldeperiodeId = meldeperiodeId,
            sakId = sakId,
            dager = dager,
            journalpostId = JournalpostIdGeneratorSerial().generer(),
        )
    }

    fun oppdaterMeldekortKommando(
        sakId: SakId = SakId.random(),
        meldekortId: MeldekortId = MeldekortId.random(),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        begrunnelse: Begrunnelse? = null,
        correlationId: CorrelationId = CorrelationId.generate(),
        dager: OppdatertMeldeperiode? = null,
        meldeperioder: List<OppdatertMeldeperiode> = listOf(
            dager ?: throw IllegalArgumentException("Enten dager eller meldeperioder må angis"),
        ),
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        skalJournalføreVedtaksbrev: Boolean = true,
        skalDistribuereVedtaksbrev: Boolean = false,
        skalJournalføreNotat: Boolean = false,
        prioritering: Prioritering? = null,
        sistEndret: LocalDateTime? = null,
    ): OppdaterMeldekortbehandlingKommando {
        return OppdaterMeldekortbehandlingKommando(
            sakId = sakId,
            meldekortId = meldekortId,
            saksbehandler = saksbehandler,
            meldeperioder = meldeperioder,
            begrunnelse = begrunnelse,
            correlationId = correlationId,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
            skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            prioritering = prioritering,
            sistEndret = sistEndret,
        )
    }

    fun sendMeldekortTilBeslutterKommando(
        sakId: SakId = SakId.random(),
        meldekortId: MeldekortId = MeldekortId.random(),
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        begrunnelse: Begrunnelse? = null,
        correlationId: CorrelationId = CorrelationId.generate(),
        dager: OppdatertMeldeperiode? = null,
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        meldingTilBeslutter: NonBlankString? = null,
    ): SendMeldekortbehandlingTilBeslutterKommando {
        return SendMeldekortbehandlingTilBeslutterKommando(
            sakId = sakId,
            meldekortId = meldekortId,
            saksbehandler = saksbehandler,
            correlationId = correlationId,
            meldingTilBeslutter = meldingTilBeslutter,
        )
    }
}

fun Meldekortbehandling.tilOppdaterMeldekortKommando(
    saksbehandler: Saksbehandler,
): OppdaterMeldekortbehandlingKommando {
    return ObjectMother.oppdaterMeldekortKommando(
        sakId = sakId,
        meldekortId = id,
        saksbehandler = saksbehandler,
        meldeperioder = meldeperioder.orEmpty().map { it.tilOppdatertMeldeperiode() },
    )
}

fun Meldekortbehandling.tilSendMeldekortTilBeslutterKommando(
    saksbehandler: Saksbehandler,
): SendMeldekortbehandlingTilBeslutterKommando {
    return ObjectMother.sendMeldekortTilBeslutterKommando(
        sakId = sakId,
        meldekortId = id,
        saksbehandler = saksbehandler,
    )
}

private fun Meldeperiodebehandling.tilOppdatertMeldeperiode(): OppdatertMeldeperiode {
    val oppdaterteDager = dager.map { dag ->
        OppdatertMeldeperiode.OppdatertDag(
            dag = dag.dato,
            status = when (dag.status) {
                MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER -> OppdaterMeldekortbehandlingKommando.Status.IKKE_RETT_TIL_TILTAKSPENGER

                MeldekortDagStatus.DELTATT_UTEN_LØNN_I_TILTAKET -> OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET

                MeldekortDagStatus.DELTATT_MED_LØNN_I_TILTAKET -> OppdaterMeldekortbehandlingKommando.Status.DELTATT_MED_LØNN_I_TILTAKET

                MeldekortDagStatus.IKKE_TILTAKSDAG -> OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG

                MeldekortDagStatus.FRAVÆR_SYK -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_SYK

                MeldekortDagStatus.FRAVÆR_SYKT_BARN -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_SYKT_BARN

                MeldekortDagStatus.FRAVÆR_GODKJENT_AV_NAV -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_GODKJENT_AV_NAV

                MeldekortDagStatus.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU

                MeldekortDagStatus.FRAVÆR_ANNET -> OppdaterMeldekortbehandlingKommando.Status.FRAVÆR_ANNET

                MeldekortDagStatus.IKKE_BESVART -> if (dag.dato.erHelg()) {
                    OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG
                } else {
                    OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET
                }
            },
        )
    }.toNonEmptyListOrNull()!!

    return OppdatertMeldeperiode(oppdaterteDager, kjedeId)
}

/**
 * @param meldeperiode Perioden meldekortet skal gjelde for.
 * Må være 14 dager, starte på en mandag og slutte på en søndag.
 * @return Meldekortdager for meldeperioden
 * @throws IllegalStateException Dersom alle dagene i en meldekortperiode er IKKE_RETT_TIL_TILTAKSPENGER er den per definisjon utfylt.
 * Dette har vi ikke støtte for i MVP.
 */
private fun genererMeldekortdagerFraMeldeperiode(
    meldeperiode: Meldeperiode,
): UtfyltMeldeperiode {
    val dager = meldeperiode.girRett.entries.map { (dato, girRett) ->
        MeldekortDag(
            dato = dato,
            status = if (girRett) MeldekortDagStatus.IKKE_BESVART else MeldekortDagStatus.IKKE_RETT_TIL_TILTAKSPENGER,
        )
    }

    return if (dager.any { it.status == MeldekortDagStatus.IKKE_BESVART }) {
        UtfyltMeldeperiode(dager, meldeperiode)
    } else {
        throw IllegalStateException("Alle dagene i en meldekortperiode er IKKE_RETT_TIL_TILTAKSPENGER. Dette har vi ikke støtte for i MVP.")
    }
}

fun OppdaterMeldekortbehandlingKommando.tilSendMeldekortTilBeslutterKommando(
    meldingTilBeslutter: NonBlankString? = null,
): SendMeldekortbehandlingTilBeslutterKommando {
    return SendMeldekortbehandlingTilBeslutterKommando(
        sakId = sakId,
        meldekortId = meldekortId,
        saksbehandler = saksbehandler,
        correlationId = correlationId,
        meldingTilBeslutter = meldingTilBeslutter,
    )
}

fun saksbehandlerFyllerUtMeldeperiodeDager(meldeperiode: Meldeperiode): OppdatertMeldeperiode {
    return OppdatertMeldeperiode(
        dager = buildList {
            val dagerFraPeriode = meldeperiode.periode.tilDager()
            require(dagerFraPeriode.size == 14)
            addAll(
                dagerFraPeriode.take(5)
                    .map {
                        OppdatertMeldeperiode.OppdatertDag(
                            it,
                            OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET,
                        )
                    },
            )
            addAll(
                dagerFraPeriode.subList(5, 7).map {
                    OppdatertMeldeperiode.OppdatertDag(
                        it,
                        OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG,
                    )
                },
            )
            addAll(
                dagerFraPeriode.subList(7, 12)
                    .map {
                        OppdatertMeldeperiode.OppdatertDag(
                            it,
                            OppdaterMeldekortbehandlingKommando.Status.DELTATT_UTEN_LØNN_I_TILTAKET,
                        )
                    },
            )
            addAll(
                dagerFraPeriode.subList(12, 14).map {
                    OppdatertMeldeperiode.OppdatertDag(
                        it,
                        OppdaterMeldekortbehandlingKommando.Status.IKKE_TILTAKSDAG,
                    )
                },
            )
        }.toNonEmptyListOrNull()!!,
        kjedeId = meldeperiode.kjedeId,
    )
}

fun Meldekortbehandlinger.tilMeldeperiodeBeregninger(clock: Clock): MeldeperiodeBeregningerVedtatt {
    return this.tilMeldekortvedtaksliste(clock).tilMeldeperiodeBeregninger()
}

fun Meldekortbehandlinger.tilMeldekortvedtaksliste(clock: Clock): Meldekortvedtaksliste {
    return this.sortedBy { it.iverksattTidspunkt }.fold(emptyList<Meldekortvedtak>()) { acc, mkb ->
        if (mkb !is Meldekortbehandling.Behandlet) {
            return@fold acc
        }

        acc.plus(mkb.opprettVedtak(acc.lastOrNull()?.utbetaling, clock))
    }.let {
        Meldekortvedtaksliste(it)
    }
}

fun Meldekortvedtaksliste.tilMeldeperiodeBeregninger(): MeldeperiodeBeregningerVedtatt {
    return MeldeperiodeBeregningerVedtatt.fraVedtaksliste(
        Vedtaksliste(
            Rammevedtaksliste.empty(),
            Meldekortvedtaksliste(this),
            Klagevedtaksliste.empty(),
        ),
    )
}

fun Meldeperiode.tilOppdatertMeldeperiodeDTO(medHelg: Boolean = false): OppdatertMeldeperiodeDTO {
    val datoer = periode.datoer.toList()

    val deltattDager = datoer
        .filter { girRett[it] == true && (!it.erHelg() || medHelg) }
        .take(maksAntallDagerForMeldeperiode)
        .toSet()

    return tilOppdatertMeldeperiodeDTO(
        datoer.map { dato ->
            when {
                girRett[dato] != true -> MeldekortDagStatusDTO.IKKE_RETT_TIL_TILTAKSPENGER
                dato in deltattDager -> MeldekortDagStatusDTO.DELTATT_UTEN_LØNN_I_TILTAKET
                else -> MeldekortDagStatusDTO.IKKE_TILTAKSDAG
            }
        },
    )
}

fun Meldeperiode.tilOppdatertMeldeperiodeDTO(vararg statuser: MeldekortDagStatusDTO): OppdatertMeldeperiodeDTO {
    return tilOppdatertMeldeperiodeDTO(statuser.toList())
}

fun Meldeperiode.tilOppdatertMeldeperiodeDTO(statuser: List<MeldekortDagStatusDTO>): OppdatertMeldeperiodeDTO {
    return OppdatertMeldeperiodeDTO(
        dager = this.periode.datoer.mapIndexed { idx, dato ->
            OppdaterMeldekortdagDTO(
                dato = dato,
                status = statuser.getOrElse(idx) {
                    if (this.girRett[dato] == true) MeldekortDagStatusDTO.IKKE_TILTAKSDAG else MeldekortDagStatusDTO.IKKE_RETT_TIL_TILTAKSPENGER
                },
            )
        }.toList(),
        kjedeId = this.kjedeId.toString(),
    )
}
