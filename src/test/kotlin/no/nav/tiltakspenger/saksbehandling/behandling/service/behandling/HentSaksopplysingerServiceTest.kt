package no.nav.tiltakspenger.saksbehandling.behandling.service.behandling

import arrow.core.Either
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.equals.shouldBeEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.runBlocking
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.httpklient.HttpKlientError
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakstype
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.infra.http.tiltakshistorikk.KunneIkkeHenteTiltakshistorikk
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.testdeltakelse
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaSisteDagMedRettEtter
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaStatistikkForMåned
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaTPVedtak
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaUtbetalingerForMåned
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaClient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengeperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengesøknader
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelseDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Tiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltakspengevedtakFraArena
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Ytelser
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengesøknad
import no.nav.tiltakspenger.saksbehandling.dagpenger.infra.http.DagpengerFakeKlient
import no.nav.tiltakspenger.saksbehandling.dagpenger.infra.http.DagpengerKlient
import no.nav.tiltakspenger.saksbehandling.felles.lukketEllerÅpenPeriode
import no.nav.tiltakspenger.saksbehandling.felles.uventetStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseMedArrangørnavn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseSomFratarRett
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.Tiltaksdeltaker
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.Tiltakskilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.TiltaksdeltakerFakeRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.tilLibsDeltakelse
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.tilUtbetalingsoversiktMetadata
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.SokosUtbetaldataClient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.YtelserMedMetadata
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.SokosUtbetaldataFakeClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UngSakFakeKlient
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse as LibsTiltaksdeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelser as LibsTiltaksdeltakelser

class HentSaksopplysingerServiceTest {

    @Test
    fun `en tiltaksdeltakelse ingen ytelser`() {
        return runBlocking {
            val fnr = Fnr.random()
            val correlationId = CorrelationId.generate()
            // Lar bruker være uten tiltak første og siste dag i perioden.
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
            val tiltaksdeltakelser = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode.fraOgMed,
                søknadTilOgMed = periode.tilOgMed,
            )
            val tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(
                tiltaksdeltakelser.second,
                periode.fraOgMed.atStartOfDay(),
            )
            val aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltaksdeltakelser.first.internDeltakelseId)

            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltaksdeltakelser.first.tilLibsDeltakelse())).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
                    return emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
                }

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse?> {
                    return null.right()
                }
            }
            val sokosUtbetaldataClient = object : SokosUtbetaldataClient {
                override suspend fun hentYtelserFraUtbetaldata(
                    fødselsnumre: Fødselsnumre,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = ingenYtelser().right()
            }
            val tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = emptyList<ArenaTPVedtak>().right()

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            }
            val tiltaksdeltakerRepo = object : TiltaksdeltakerRepo {
                override fun hentEllerLagre(
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ): TiltaksdeltakerId {
                    return tiltaksdeltakelser.first.internDeltakelseId
                }

                override fun lagre(
                    id: TiltaksdeltakerId,
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ) {}

                override fun hentInternId(eksternId: String): TiltaksdeltakerId? {
                    return null
                }

                override fun hentEksternId(id: TiltaksdeltakerId, sessionContext: SessionContext?): String {
                    return tiltaksdeltakelser.first.eksternDeltakelseId
                }

                override fun hentTiltaksdeltaker(eksternId: String): Tiltaksdeltaker? {
                    return null
                }

                override fun oppdaterEksternIdForTiltaksdeltaker(
                    tiltaksdeltaker: Tiltaksdeltaker,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun registrerUbehandletEndring(
                    id: TiltaksdeltakerId,
                    sakId: SakId,
                    tidspunkt: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun hentMedUbehandledeEndringer(eldreEnn: LocalDateTime): List<Tiltaksdeltaker> {
                    return emptyList()
                }

                override fun markerEndringSomBehandlet(
                    id: TiltaksdeltakerId,
                    forventetSisteUbehandletEndring: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }
            }
            val ungSakKlient = UngSakFakeKlient()
            val fyr = ObjectMother.personopplysningKjedeligFyr(fnr = fnr)
            val service = HentSaksopplysingerService(
                hentPersonopplysninger = { fyr },
                hentNåværendeOgHistoriskeFnr = { Fødselsnumre(it).right() },
                tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
                sokosUtbetaldataClient = sokosUtbetaldataClient,
                ungSakKlient = ungSakKlient,
                ungSakErPåslått = false,
                dagpengerKlient = DagpengerFakeKlient(),
                clock = clock,
                tiltakspengerArenaClient = tiltakspengerArenaClient,
                tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            )

            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = correlationId,
                tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
                aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            result.fødselsdato shouldBeEqual fyr.fødselsdato
            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(tiltaksdeltakelser.first)
            result.periode!! shouldBeEqual (2 til 30.januar(2023))
            result.ytelser shouldBeEqual Ytelser.IngenTreff(
                oppslagsperiode = 1.desember(2022) til 31.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.tiltakspengevedtakFraArena shouldBeEqual TiltakspengevedtakFraArena.IngenTreff(
                oppslagsperiode = 2.desember(2022) til 30.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.dagpenger shouldBeEqual Dagpengeperioder.IngenTreff(
                oppslagsperiode = 2.desember(2022) til 30.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.dagpengesøknader shouldBeEqual Dagpengesøknader.IngenTreff(
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `mangler fraOgMed og tilOgMed i registre`() {
        return runBlocking {
            val fnr = Fnr.random()
            val correlationId = CorrelationId.generate()
            // Lar bruker være uten tiltak første og siste dag i perioden.
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
            val tiltaksdeltakelser = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode.fraOgMed,
                søknadTilOgMed = periode.tilOgMed,
                registerFraOgMed = null,
                registerTilOgMed = null,
            )
            val tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(
                tiltaksdeltakelser.second,
                periode.fraOgMed.atStartOfDay(),
            )
            val aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltaksdeltakelser.first.internDeltakelseId)

            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltaksdeltakelser.first.tilLibsDeltakelse())).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
                    return emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
                }

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse?> {
                    return null.right()
                }
            }
            val sokosUtbetaldataClient = object : SokosUtbetaldataClient {
                override suspend fun hentYtelserFraUtbetaldata(
                    fødselsnumre: Fødselsnumre,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = ingenYtelser().right()
            }
            val tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = emptyList<ArenaTPVedtak>().right()

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            }
            val tiltaksdeltakerRepo = object : TiltaksdeltakerRepo {
                override fun hentEllerLagre(
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ): TiltaksdeltakerId {
                    return tiltaksdeltakelser.first.internDeltakelseId
                }

                override fun lagre(
                    id: TiltaksdeltakerId,
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ) {}

                override fun hentInternId(eksternId: String): TiltaksdeltakerId? {
                    return null
                }

                override fun hentEksternId(id: TiltaksdeltakerId, sessionContext: SessionContext?): String {
                    return tiltaksdeltakelser.first.eksternDeltakelseId
                }

                override fun hentTiltaksdeltaker(eksternId: String): Tiltaksdeltaker? {
                    return null
                }

                override fun oppdaterEksternIdForTiltaksdeltaker(
                    tiltaksdeltaker: Tiltaksdeltaker,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun registrerUbehandletEndring(
                    id: TiltaksdeltakerId,
                    sakId: SakId,
                    tidspunkt: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun hentMedUbehandledeEndringer(eldreEnn: LocalDateTime): List<Tiltaksdeltaker> {
                    return emptyList()
                }

                override fun markerEndringSomBehandlet(
                    id: TiltaksdeltakerId,
                    forventetSisteUbehandletEndring: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }
            }
            val ungSakKlient = UngSakFakeKlient()
            val fyr = ObjectMother.personopplysningKjedeligFyr(fnr = fnr)
            val service = HentSaksopplysingerService(
                hentPersonopplysninger = { fyr },
                hentNåværendeOgHistoriskeFnr = { Fødselsnumre(it).right() },
                tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
                sokosUtbetaldataClient = sokosUtbetaldataClient,
                ungSakKlient = ungSakKlient,
                ungSakErPåslått = false,
                dagpengerKlient = DagpengerFakeKlient(),
                clock = clock,
                tiltakspengerArenaClient = tiltakspengerArenaClient,
                tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            )
            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = correlationId,
                tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
                aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = true,
            )
            result.fødselsdato shouldBeEqual fyr.fødselsdato
            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(tiltaksdeltakelser.first)
            result.periode.shouldBeNull()
            result.ytelser shouldBeEqual Ytelser.IkkeBehandlingsgrunnlag
            result.tiltakspengevedtakFraArena shouldBeEqual TiltakspengevedtakFraArena.IkkeBehandlingsgrunnlag
            result.dagpenger shouldBeEqual Dagpengeperioder.IkkeBehandlingsgrunnlag
            result.dagpengesøknader shouldBeEqual Dagpengesøknader.IkkeBehandlingsgrunnlag
        }
    }

    @Test
    fun `søknadsperiode er en subperiode av registerperiode`() {
        return runBlocking {
            val fnr = Fnr.random()
            val correlationId = CorrelationId.generate()
            // Lar bruker være uten tiltak første og siste dag i perioden.
            val søknadsperiode: Periode = 3.januar(2023) til 29.januar(2023)
            val registerperiode: Periode = 2.januar(2023) til 30.januar(2023)
            val clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
            val tiltaksdeltakelser = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = søknadsperiode.fraOgMed,
                søknadTilOgMed = søknadsperiode.tilOgMed,
                registerFraOgMed = registerperiode.fraOgMed,
                registerTilOgMed = registerperiode.tilOgMed,
            )
            val tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(
                tiltaksdeltakelser.second,
                søknadsperiode.fraOgMed.atStartOfDay(),
            )
            val aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltaksdeltakelser.first.internDeltakelseId)

            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltaksdeltakelser.first.tilLibsDeltakelse())).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
                    return emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
                }

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse?> {
                    return null.right()
                }
            }
            val sokosUtbetaldataClient = object : SokosUtbetaldataClient {
                override suspend fun hentYtelserFraUtbetaldata(
                    fødselsnumre: Fødselsnumre,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = ingenYtelser().right()
            }
            val tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = listOf(
                    ArenaTPVedtak(
                        fraOgMed = 12.desember(2022),
                        tilOgMed = 15.januar(2023),
                        rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                        vedtakId = 123L,
                    ),
                ).right()

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            }
            val tiltaksdeltakerRepo = object : TiltaksdeltakerRepo {
                override fun hentEllerLagre(
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ): TiltaksdeltakerId {
                    return tiltaksdeltakelser.first.internDeltakelseId
                }

                override fun lagre(
                    id: TiltaksdeltakerId,
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ) {}

                override fun hentInternId(eksternId: String): TiltaksdeltakerId? {
                    return null
                }

                override fun hentEksternId(id: TiltaksdeltakerId, sessionContext: SessionContext?): String {
                    return tiltaksdeltakelser.first.eksternDeltakelseId
                }

                override fun hentTiltaksdeltaker(eksternId: String): Tiltaksdeltaker? {
                    return null
                }

                override fun oppdaterEksternIdForTiltaksdeltaker(
                    tiltaksdeltaker: Tiltaksdeltaker,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun registrerUbehandletEndring(
                    id: TiltaksdeltakerId,
                    sakId: SakId,
                    tidspunkt: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun hentMedUbehandledeEndringer(eldreEnn: LocalDateTime): List<Tiltaksdeltaker> {
                    return emptyList()
                }

                override fun markerEndringSomBehandlet(
                    id: TiltaksdeltakerId,
                    forventetSisteUbehandletEndring: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }
            }
            val ungSakKlient = UngSakFakeKlient()
            val fyr = ObjectMother.personopplysningKjedeligFyr(fnr = fnr)
            val service = HentSaksopplysingerService(
                hentPersonopplysninger = { fyr },
                hentNåværendeOgHistoriskeFnr = { Fødselsnumre(it).right() },
                tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
                sokosUtbetaldataClient = sokosUtbetaldataClient,
                ungSakKlient = ungSakKlient,
                ungSakErPåslått = false,
                dagpengerKlient = DagpengerFakeKlient(),
                clock = clock,
                tiltakspengerArenaClient = tiltakspengerArenaClient,
                tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            )
            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = correlationId,
                tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
                aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = true,
            )
            result.fødselsdato shouldBeEqual fyr.fødselsdato
            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(tiltaksdeltakelser.first)
            result.periode!! shouldBeEqual (2.januar(2023) til 30.januar(2023))
            result.ytelser shouldBeEqual Ytelser.IngenTreff(
                oppslagsperiode = 1.desember(2022) til 31.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.tiltakspengevedtakFraArena shouldBeEqual TiltakspengevedtakFraArena.Treff(
                value = listOf(
                    ArenaTPVedtak(
                        fraOgMed = 12.desember(2022),
                        tilOgMed = 15.januar(2023),
                        rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
                        vedtakId = 123L,
                    ),
                ).toNonEmptyListOrThrow(),
                oppslagsperiode = 2.desember(2022) til 30.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `2 tiltak med overlapp`() {
        return runBlocking {
            val fnr = Fnr.random()
            val correlationId = CorrelationId.generate()
            // Lar bruker være uten tiltak første og siste dag i perioden.
            val periode1: Periode = 3.januar(2023) til 29.januar(2023)
            val periode2: Periode = 26.januar(2023) til 15.februar(2023)
            val clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
            val tiltak1 = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode1.fraOgMed,
                søknadTilOgMed = periode1.tilOgMed,
            )
            val tiltak2 = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode2.fraOgMed,
                søknadTilOgMed = periode2.tilOgMed,
            )
            val tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(
                listOf(
                    TiltaksdeltakelseDetErSøktTiltakspengerFor(tiltak1.second, periode1.fraOgMed.atStartOfDay()),
                    TiltaksdeltakelseDetErSøktTiltakspengerFor(tiltak2.second, periode2.fraOgMed.atStartOfDay()),
                ),
            )
            // Simulerer at vi søknadsbehandler tiltak1.
            // Tiltak2 overlapper og algoritmen vil da hente begge tiltakene.
            val aktuelleTiltaksdeltakelserForBehandlingen = listOf(
                tiltak1.first.internDeltakelseId,
            )

            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltak1.first.tilLibsDeltakelse(), tiltak2.first.tilLibsDeltakelse())).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
                    return emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
                }

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse?> {
                    return null.right()
                }
            }
            val sokosUtbetaldataClient = object : SokosUtbetaldataClient {
                override suspend fun hentYtelserFraUtbetaldata(
                    fødselsnumre: Fødselsnumre,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = ingenYtelser().right()
            }
            val tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = emptyList<ArenaTPVedtak>().right()

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            }
            val tiltaksdeltakerRepo = object : TiltaksdeltakerRepo {
                override fun hentEllerLagre(
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ): TiltaksdeltakerId {
                    return when (eksternId) {
                        tiltak1.first.eksternDeltakelseId -> {
                            tiltak1.first.internDeltakelseId
                        }

                        tiltak2.first.eksternDeltakelseId -> {
                            tiltak2.first.internDeltakelseId
                        }

                        else -> {
                            throw IllegalArgumentException("Ukjent tiltak")
                        }
                    }
                }

                override fun lagre(
                    id: TiltaksdeltakerId,
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ) {}

                override fun hentInternId(eksternId: String): TiltaksdeltakerId? {
                    return null
                }

                override fun hentEksternId(id: TiltaksdeltakerId, sessionContext: SessionContext?): String {
                    return when (id) {
                        tiltak1.first.internDeltakelseId -> {
                            tiltak1.first.eksternDeltakelseId
                        }

                        tiltak2.first.internDeltakelseId -> {
                            tiltak2.first.eksternDeltakelseId
                        }

                        else -> {
                            throw IllegalArgumentException("Ukjent eksternId")
                        }
                    }
                }

                override fun hentTiltaksdeltaker(eksternId: String): Tiltaksdeltaker? {
                    return null
                }

                override fun oppdaterEksternIdForTiltaksdeltaker(
                    tiltaksdeltaker: Tiltaksdeltaker,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun registrerUbehandletEndring(
                    id: TiltaksdeltakerId,
                    sakId: SakId,
                    tidspunkt: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun hentMedUbehandledeEndringer(eldreEnn: LocalDateTime): List<Tiltaksdeltaker> {
                    return emptyList()
                }

                override fun markerEndringSomBehandlet(
                    id: TiltaksdeltakerId,
                    forventetSisteUbehandletEndring: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }
            }
            val ungSakKlient = UngSakFakeKlient()
            val fyr = ObjectMother.personopplysningKjedeligFyr(fnr = fnr)
            val service = HentSaksopplysingerService(
                hentPersonopplysninger = { fyr },
                hentNåværendeOgHistoriskeFnr = { Fødselsnumre(it).right() },
                tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
                sokosUtbetaldataClient = sokosUtbetaldataClient,
                ungSakKlient = ungSakKlient,
                ungSakErPåslått = false,
                dagpengerKlient = DagpengerFakeKlient(),
                clock = clock,
                tiltakspengerArenaClient = tiltakspengerArenaClient,
                tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            )
            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = correlationId,
                tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
                aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = true,
            )
            result.fødselsdato shouldBeEqual fyr.fødselsdato
            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(listOf(tiltak1.first, tiltak2.first))
            result.periode!! shouldBeEqual (3.januar(2023) til 15.februar(2023))
            result.ytelser shouldBeEqual Ytelser.IngenTreff(
                // Dagens dato er 1. februar
                oppslagsperiode = 1.desember(2022) til 1.februar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.tiltakspengevedtakFraArena shouldBeEqual TiltakspengevedtakFraArena.IngenTreff(
                oppslagsperiode = 3.desember(2022) til 15.februar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `2 tiltak uten overlapp`() {
        // Kommentar jah: Dette er ikke aktuelt for søknadsbehandling, men for revurering.
        // Foreløpig behandler vi denne som om de overlapper, men bør på sikt endre det.
        return runBlocking {
            val fnr = Fnr.random()
            val correlationId = CorrelationId.generate()
            // Lar bruker være uten tiltak første og siste dag i perioden.
            val periode1: Periode = 3.januar(2023) til 24.januar(2023)
            val periode2: Periode = 26.januar(2023) til 15.februar(2023)
            val clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
            val tiltak1 = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode1.fraOgMed,
                søknadTilOgMed = periode1.tilOgMed,
            )
            val tiltak2 = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode2.fraOgMed,
                søknadTilOgMed = periode2.tilOgMed,
            )
            val tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(
                listOf(
                    TiltaksdeltakelseDetErSøktTiltakspengerFor(tiltak1.second, periode1.fraOgMed.atStartOfDay()),
                    TiltaksdeltakelseDetErSøktTiltakspengerFor(tiltak2.second, periode2.fraOgMed.atStartOfDay()),
                ),
            )
            val aktuelleTiltaksdeltakelserForBehandlingen = listOf(
                tiltak1.first.internDeltakelseId,
                tiltak2.first.internDeltakelseId,
            )

            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltak1.first.tilLibsDeltakelse(), tiltak2.first.tilLibsDeltakelse())).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
                    return emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
                }

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse?> {
                    return null.right()
                }
            }
            val sokosUtbetaldataClient = object : SokosUtbetaldataClient {
                override suspend fun hentYtelserFraUtbetaldata(
                    fødselsnumre: Fødselsnumre,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = ingenYtelser().right()
            }
            val tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = emptyList<ArenaTPVedtak>().right()

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            }
            val tiltaksdeltakerRepo = object : TiltaksdeltakerRepo {
                override fun hentEllerLagre(
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ): TiltaksdeltakerId {
                    return when (eksternId) {
                        tiltak1.first.eksternDeltakelseId -> {
                            tiltak1.first.internDeltakelseId
                        }

                        tiltak2.first.eksternDeltakelseId -> {
                            tiltak2.first.internDeltakelseId
                        }

                        else -> {
                            throw IllegalArgumentException("Ukjent tiltak")
                        }
                    }
                }

                override fun lagre(
                    id: TiltaksdeltakerId,
                    eksternId: String,
                    tiltakskode: String,
                    sakId: SakId,
                    sessionContext: SessionContext?,
                ) {}

                override fun hentInternId(eksternId: String): TiltaksdeltakerId? {
                    return null
                }

                override fun hentEksternId(id: TiltaksdeltakerId, sessionContext: SessionContext?): String {
                    return when (id) {
                        tiltak1.first.internDeltakelseId -> {
                            tiltak1.first.eksternDeltakelseId
                        }

                        tiltak2.first.internDeltakelseId -> {
                            tiltak2.first.eksternDeltakelseId
                        }

                        else -> {
                            throw IllegalArgumentException("Ukjent eksternId")
                        }
                    }
                }

                override fun hentTiltaksdeltaker(eksternId: String): Tiltaksdeltaker? {
                    return null
                }

                override fun oppdaterEksternIdForTiltaksdeltaker(
                    tiltaksdeltaker: Tiltaksdeltaker,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun registrerUbehandletEndring(
                    id: TiltaksdeltakerId,
                    sakId: SakId,
                    tidspunkt: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }

                override fun hentMedUbehandledeEndringer(eldreEnn: LocalDateTime): List<Tiltaksdeltaker> {
                    return emptyList()
                }

                override fun markerEndringSomBehandlet(
                    id: TiltaksdeltakerId,
                    forventetSisteUbehandletEndring: LocalDateTime,
                    sessionContext: SessionContext?,
                ) {
                }
            }
            val ungSakKlient = UngSakFakeKlient()
            val fyr = ObjectMother.personopplysningKjedeligFyr(fnr = fnr)
            val service = HentSaksopplysingerService(
                hentPersonopplysninger = { fyr },
                hentNåværendeOgHistoriskeFnr = { Fødselsnumre(it).right() },
                tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
                sokosUtbetaldataClient = sokosUtbetaldataClient,
                ungSakKlient = ungSakKlient,
                ungSakErPåslått = false,
                dagpengerKlient = DagpengerFakeKlient(),
                clock = clock,
                tiltakspengerArenaClient = tiltakspengerArenaClient,
                tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            )
            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = correlationId,
                tiltaksdeltakelserDetErSøktTiltakspengerFor = tiltaksdeltakelserDetErSøktTiltakspengerFor,
                aktuelleTiltaksdeltakelserForBehandlingen = aktuelleTiltaksdeltakelserForBehandlingen,
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )
            result.fødselsdato shouldBeEqual fyr.fødselsdato
            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(listOf(tiltak1.first, tiltak2.first))
            result.periode!! shouldBeEqual (3.januar(2023) til 15.februar(2023))
            result.ytelser shouldBeEqual Ytelser.IngenTreff(
                // Dagens dato er 1. februar
                oppslagsperiode = 1.desember(2022) til 1.februar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
            result.tiltakspengevedtakFraArena shouldBeEqual TiltakspengevedtakFraArena.IngenTreff(
                oppslagsperiode = 3.desember(2022) til 15.februar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `lønnstilskudd som overlapper saksopplysningsperioden tas med, inkludert tvilstilfellene`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val overlapper = lønnstilskudd("TA1", 1.januar(2023), 31.januar(2023))
            val overlapperIkke = lønnstilskudd("TA2", 1.mars(2023), 31.mars(2023))
            val utenDatoer = lønnstilskudd("TA3", null, null)
            val starterEtter = lønnstilskudd("TA4", 1.mars(2023), null)
            val service = serviceMedTiltakshistorikk(tiltak.first, overlapper, overlapperIkke, utenDatoer, starterEtter)

            val result = service.hentSaksopplysningerFraRegistre(
                fnr = Fnr.random(),
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            result.tiltaksdeltakelser shouldBeEqual Tiltaksdeltakelser(tiltak.first)
            result.tiltaksdeltakelserSomFratarRett.map { it.eksternDeltakelseId } shouldBeEqual listOf("TA1", "TA3")
            result.tiltaksdeltakelserSomFratarRett.first() shouldBeEqual TiltaksdeltakelseSomFratarRett(
                eksternDeltakelseId = "TA1",
                typeNavn = "Oppfølging",
                tiltakskodeFraKilden = "MIDLONTIL",
                periode = lukketEllerÅpenPeriode(1.januar(2023), 31.januar(2023)),
                deltakelseStatus = TiltakDeltakerstatus.Deltar,
                deltakelseProsent = 60f,
                antallDagerPerUke = 3f,
                kilde = Tiltakskilde.Komet,
            )
        }
    }

    @Test
    fun `ingen lønnstilskudd når det ikke finnes noen saksopplysningsperiode`() {
        runBlocking {
            val tiltak = ObjectMother.tiltakOgSøknadstiltak()
            val service = serviceMedTiltakshistorikk(tiltak.first, lønnstilskudd("TA1", null, null))

            val result = service.hentSaksopplysningerFraRegistre(
                fnr = Fnr.random(),
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor.empty(),
                aktuelleTiltaksdeltakelserForBehandlingen = emptyList(),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            result.periode.shouldBeNull()
            result.tiltaksdeltakelserSomFratarRett.shouldBeEmpty()
        }
    }

    @Test
    fun `kaster når ytelser fra Utbetaldata ikke kan hentes`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val service = serviceMedTiltakshistorikk(tiltak.first, ytelser = uventetStatus().left())

            shouldThrow<IllegalStateException> {
                service.hentSaksopplysningerFraRegistre(
                    fnr = Fnr.random(),
                    correlationId = CorrelationId.generate(),
                    tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                    aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                    sakId = SakId.random(),
                    inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
                )
            }.message shouldStartWith "Kunne ikke hente ytelser fra Utbetaldata."
        }
    }

    @Test
    fun `alle fødselsnumre fra PDL sendes til Utbetaldata`() {
        runBlocking {
            // Nåværende og historiske fødselsnumre gir ett oppslag med alle identene
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val gjeldende = Fnr.random()
            val tidligere = listOf(Fnr.random(), Fnr.random())
            val utbetaldata = SokosUtbetaldataFakeClient()
            var pdlKall = 0
            val service = serviceMedTiltakshistorikk(
                tiltak.first,
                fødselsnumre = {
                    pdlKall++
                    Fødselsnumre(gjeldende = it, tidligere = tidligere)
                },
                sokosUtbetaldataClient = utbetaldata,
            )

            service.hentSaksopplysningerFraRegistre(
                fnr = gjeldende,
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            pdlKall shouldBe 1
            utbetaldata.oppslag.map { it.identer } shouldBe listOf(nonEmptyListOf(gjeldende) + tidligere)
        }
    }

    @Test
    fun `kaster når tiltakspengevedtak fra Arena ikke kan hentes`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val service = serviceMedTiltakshistorikk(tiltak.first, arenavedtak = uventetStatus().left())

            shouldThrow<IllegalStateException> {
                service.hentSaksopplysningerFraRegistre(
                    fnr = Fnr.random(),
                    correlationId = CorrelationId.generate(),
                    tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                    aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                    sakId = SakId.random(),
                    inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
                )
            }.message shouldStartWith "Kunne ikke hente tiltakspengevedtak fra Arena."
        }
    }

    @Test
    fun `ung-sak kalles ikke når bryteren er avslått`() {
        runBlocking {
            val periode = 2.januar(2023) til 30.januar(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = false)
            val sokosYtelse = Ytelse.Kjent(Ytelsetype.UNGDOMSPROGRAMYTELSE, "Ungdomsprogram ytelse", perioder = listOf(periode))
            val ungSakYtelse = Ytelse.Kjent(Ytelsetype.AKTIVITETSPENGER, "AKTIVITETSPENGER", perioder = listOf(periode))
            oppslag.utbetaldata.leggTilYtelser(oppslag.fnr, listOf(sokosYtelse))
            oppslag.ungSak.leggTilYtelser(oppslag.fnr, listOf(ungSakYtelse))

            val ytelser = oppslag.hentYtelser()

            oppslag.ungSak.oppslag.shouldBeEmpty()
            ytelser.value shouldBe listOf(sokosYtelse)
            ytelser.oppslagsperiode shouldBe (1.desember(2022) til 31.januar(2023))
        }
    }

    @Test
    fun `ikke behandlingsgrunnlag ved framtidig deltakelse når ung-sak-bryteren er avslått`() {
        runBlocking {
            val oppslag = Ytelsesoppslag(10.april(2023) til 30.april(2023), ungSakErPåslått = false)

            val ytelser = oppslag.hentYtelser()

            oppslag.pdlKall shouldBe 0
            oppslag.utbetaldata.oppslag.shouldBeEmpty()
            oppslag.ungSak.oppslag.shouldBeEmpty()
            ytelser.shouldBeInstanceOf<Ytelser.IkkeBehandlingsgrunnlag>()
        }
    }

    @Test
    fun `slår sammen ytelser fra sokos og ung-sak når bryteren er påslått`() {
        runBlocking {
            val periode = 2.januar(2023) til 20.januar(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)
            val sokosYtelse = Ytelse.Kjent(Ytelsetype.AAP, "Arbeidsavklaringspenger", perioder = listOf(periode))
            val ungSakYtelser = listOf(
                Ytelse.Kjent(Ytelsetype.AKTIVITETSPENGER, "AKTIVITETSPENGER", perioder = listOf(periode)),
                Ytelse.Ukjent(kildetekst = "UKJENT_YTELSE", perioder = listOf(periode)),
            )
            oppslag.utbetaldata.leggTilYtelser(oppslag.fnr, listOf(sokosYtelse))
            oppslag.ungSak.leggTilYtelser(oppslag.fnr, ungSakYtelser)

            val ytelser = oppslag.hentYtelser()

            oppslag.ungSak.oppslag shouldBe listOf(
                UngSakFakeKlient.Oppslag(oppslag.fnr, periode = 1.desember(2022) til 20.januar(2023)),
            )
            oppslag.utbetaldata.oppslag shouldBe listOf(
                SokosUtbetaldataFakeClient.Oppslag(identer = nonEmptyListOf(oppslag.fnr), periode = 1.desember(2022) til 31.januar(2023)),
            )
            ytelser.value shouldBe listOf(sokosYtelse) + ungSakYtelser
            ytelser.oppslagsperiode shouldBe (1.desember(2022) til 31.januar(2023))
        }
    }

    @Test
    fun `oppslagsperioden dekker til ung-sak sin sluttdato når deltakelsen løper forbi dagens dato`() {
        runBlocking {
            val periode = 2.januar(2023) til 20.februar(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)

            val ytelser = oppslag.hentYtelser()

            oppslag.ungSak.oppslag shouldBe listOf(
                UngSakFakeKlient.Oppslag(oppslag.fnr, periode = 1.desember(2022) til 20.februar(2023)),
            )
            oppslag.utbetaldata.oppslag shouldBe listOf(
                SokosUtbetaldataFakeClient.Oppslag(identer = nonEmptyListOf(oppslag.fnr), periode = 1.desember(2022) til 1.februar(2023)),
            )
            ytelser.oppslagsperiode shouldBe (1.desember(2022) til 20.februar(2023))
        }
    }

    @Test
    fun `gir IngenTreff med sammenslått oppslagsperiode når begge kildene svarer uten treff`() {
        runBlocking {
            val periode = 2.januar(2023) til 20.januar(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)

            val ytelser = oppslag.hentYtelser()

            ytelser.shouldBeInstanceOf<Ytelser.IngenTreff>()
            ytelser.oppslagsperiode shouldBe (1.desember(2022) til 31.januar(2023))
            ytelser.oppslagstidspunkt shouldBe LocalDateTime.of(2023, 2, 1, 0, 0)
        }
    }

    @Test
    fun `gir IngenTreff med ung-sak sin periode når sokos ikke spørres og ung-sak svarer uten treff`() {
        runBlocking {
            val periode = 10.april(2023) til 30.april(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)

            val ytelser = oppslag.hentYtelser()

            oppslag.pdlKall shouldBe 0
            oppslag.utbetaldata.oppslag.shouldBeEmpty()
            oppslag.ungSak.oppslag shouldBe listOf(
                UngSakFakeKlient.Oppslag(oppslag.fnr, periode = 1.mars(2023) til 30.april(2023)),
            )
            ytelser.shouldBeInstanceOf<Ytelser.IngenTreff>()
            ytelser.oppslagsperiode shouldBe (1.mars(2023) til 30.april(2023))
            ytelser.oppslagstidspunkt shouldBe LocalDateTime.of(2023, 2, 1, 0, 0)
        }
    }

    @Test
    fun `kaster når utbetaldata feiler selv om ung-sak er påslått`() {
        runBlocking {
            val periode = 2.januar(2023) til 20.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode.fraOgMed,
                søknadTilOgMed = periode.tilOgMed,
            )
            val service = serviceMedTiltakshistorikk(
                tiltak = tiltak.first,
                ytelser = uventetStatus().left(),
                ungSakErPåslått = true,
            )

            shouldThrow<IllegalStateException> {
                service.hentSaksopplysningerFraRegistre(
                    fnr = Fnr.random(),
                    correlationId = CorrelationId.generate(),
                    tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                    aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                    sakId = SakId.random(),
                    inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
                )
            }.message shouldStartWith "Kunne ikke hente ytelser fra Utbetaldata."
        }
    }

    @Test
    fun `beholder ungdomsprogramytelsen fra både sokos og ung-sak`() {
        runBlocking {
            val periode = 2.januar(2023) til 20.januar(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)
            val sokosYtelse = Ytelse.Kjent(
                ytelsetype = Ytelsetype.UNGDOMSPROGRAMYTELSE,
                kildetekst = "Ungdomsprogram ytelse",
                perioder = listOf(2.januar(2023) til 10.januar(2023)),
            )
            val ungSakYtelse = Ytelse.Kjent(
                ytelsetype = Ytelsetype.UNGDOMSPROGRAMYTELSE,
                kildetekst = "UNGDOMSPROGRAMYTELSE",
                perioder = listOf(11.januar(2023) til 20.januar(2023)),
            )
            oppslag.utbetaldata.leggTilYtelser(oppslag.fnr, listOf(sokosYtelse))
            oppslag.ungSak.leggTilYtelser(oppslag.fnr, listOf(ungSakYtelse))

            val ytelser = oppslag.hentYtelser()

            ytelser.value shouldBe listOf(sokosYtelse, ungSakYtelse)
        }
    }

    @Test
    fun `kaller bare ung-sak når sokos-perioden ligger utenfor oppslagsområdet`() {
        runBlocking {
            val periode = 10.april(2023) til 30.april(2023)
            val oppslag = Ytelsesoppslag(periode, ungSakErPåslått = true)
            val ungSakYtelse = listOf(Ytelse.Kjent(Ytelsetype.UNGDOMSPROGRAMYTELSE, "UNGDOMSPROGRAMYTELSE", perioder = listOf(periode)))
            oppslag.ungSak.leggTilYtelser(oppslag.fnr, ungSakYtelse)

            val ytelser = oppslag.hentYtelser()

            oppslag.pdlKall shouldBe 0
            oppslag.utbetaldata.oppslag.shouldBeEmpty()
            oppslag.ungSak.oppslag shouldBe listOf(
                UngSakFakeKlient.Oppslag(oppslag.fnr, periode = 1.mars(2023) til 30.april(2023)),
            )
            ytelser.value shouldBe ungSakYtelse
            ytelser.oppslagsperiode shouldBe (1.mars(2023) til 30.april(2023))
        }
    }

    @Test
    fun `kaster når ytelser fra ung-sak ikke kan hentes`() {
        runBlocking {
            val oppslag = Ytelsesoppslag(2.januar(2023) til 30.januar(2023), ungSakErPåslått = true)
            oppslag.ungSak.leggTilFeil(oppslag.fnr, feil = uventetStatus())

            shouldThrow<IllegalStateException> {
                oppslag.hentYtelser()
            }.message shouldStartWith "Kunne ikke hente ytelser fra ung-sak."
        }
    }

    @Test
    fun `kun gjeldende fødselsnummer sendes til ung-sak`() {
        runBlocking {
            val tidligere = listOf(Fnr.random(), Fnr.random())
            val oppslag = Ytelsesoppslag(2.januar(2023) til 30.januar(2023), ungSakErPåslått = true, tidligere = tidligere)

            oppslag.hentYtelser()

            oppslag.utbetaldata.oppslag.map { it.identer } shouldBe listOf(nonEmptyListOf(oppslag.fnr) + tidligere)
            oppslag.ungSak.oppslag.map { it.fnr } shouldBe listOf(oppslag.fnr)
        }
    }

    @Test
    fun `dagpenger hentes for saksopplysningsperioden utvidet 31 dager bakover`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val dagpengeperiode = Dagpengeperiode(
                fraOgMed = 1.desember(2022),
                tilOgMed = null,
                ytelsetype = Dagpengeperiode.Ytelsetype.ORDINÆRE_DAGPENGER,
                kilde = Dagpengeperiode.Kilde.DP_SAK,
            )
            val forespurtePerioder = mutableListOf<Periode>()
            val dagpengerKlient = object : DagpengerKlient {
                override suspend fun hentDagpengeperioder(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengeperiode>> {
                    forespurtePerioder.add(periode)
                    return listOf(dagpengeperiode).right()
                }

                override suspend fun hentDagpengesøknader(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengesøknad>> = emptyList<Dagpengesøknad>().right()
            }
            val service = serviceMedTiltakshistorikk(tiltak.first, dagpengerKlient = dagpengerKlient)

            val result = service.hentSaksopplysningerFraRegistre(
                fnr = Fnr.random(),
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            forespurtePerioder shouldBe listOf(2.desember(2022) til 30.januar(2023))
            result.dagpenger shouldBeEqual Dagpengeperioder.Treff(
                value = nonEmptyListOf(dagpengeperiode),
                oppslagsperiode = 2.desember(2022) til 30.januar(2023),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `kaster når dagpenger ikke kan hentes`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val dagpengerKlient = object : DagpengerKlient {
                override suspend fun hentDagpengeperioder(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengeperiode>> = uventetStatus().left()

                override suspend fun hentDagpengesøknader(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengesøknad>> = emptyList<Dagpengesøknad>().right()
            }
            val service = serviceMedTiltakshistorikk(tiltak.first, dagpengerKlient = dagpengerKlient)

            shouldThrow<IllegalStateException> {
                service.hentSaksopplysningerFraRegistre(
                    fnr = Fnr.random(),
                    correlationId = CorrelationId.generate(),
                    tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                    aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                    sakId = SakId.random(),
                    inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
                )
            }.message shouldStartWith "Kunne ikke hente dagpenger fra dp-datadeling."
        }
    }

    @Test
    fun `dagpengesøknader hentes og sorteres med nyeste først`() {
        runBlocking {
            val fnr = Fnr.random()
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val eldre = Dagpengesøknad(
                søknadId = UUID.randomUUID(),
                innsendt = LocalDateTime.of(2022, 6, 1, 9, 0),
                tilstand = Dagpengesøknad.Tilstand.FERDIG,
                utfall = "Innvilgelse",
            )
            val nyere = Dagpengesøknad(
                søknadId = UUID.randomUUID(),
                innsendt = LocalDateTime.of(2023, 1, 10, 9, 0),
                tilstand = Dagpengesøknad.Tilstand.UNDER_BEHANDLING,
                utfall = null,
            )
            val dagpengerKlient = DagpengerFakeKlient().apply { leggTilDagpengesøknader(fnr, listOf(eldre, nyere)) }
            val service = serviceMedTiltakshistorikk(tiltak.first, dagpengerKlient = dagpengerKlient)

            val result = service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            )

            result.dagpengesøknader shouldBeEqual Dagpengesøknader.Treff(
                value = nonEmptyListOf(nyere, eldre),
                oppslagstidspunkt = LocalDateTime.of(2023, 2, 1, 0, 0),
            )
        }
    }

    @Test
    fun `kaster når dagpengesøknader ikke kan hentes`() {
        runBlocking {
            val periode: Periode = 2.januar(2023) til 30.januar(2023)
            val tiltak = ObjectMother.tiltakOgSøknadstiltak(søknadFraOgMed = periode.fraOgMed, søknadTilOgMed = periode.tilOgMed)
            val dagpengerKlient = object : DagpengerKlient {
                override suspend fun hentDagpengeperioder(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengeperiode>> = emptyList<Dagpengeperiode>().right()

                override suspend fun hentDagpengesøknader(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ): Either<HttpKlientError, List<Dagpengesøknad>> = uventetStatus().left()
            }
            val service = serviceMedTiltakshistorikk(tiltak.first, dagpengerKlient = dagpengerKlient)

            shouldThrow<IllegalStateException> {
                service.hentSaksopplysningerFraRegistre(
                    fnr = Fnr.random(),
                    correlationId = CorrelationId.generate(),
                    tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(tiltak.second, periode.fraOgMed.atStartOfDay()),
                    aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.first.internDeltakelseId),
                    sakId = SakId.random(),
                    inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
                )
            }.message shouldStartWith "Kunne ikke hente dagpengesøknader fra dp-datadeling."
        }
    }

    /** [serviceMedTiltakshistorikk] setter dagens dato til 1. februar 2023. */
    private inner class Ytelsesoppslag(
        private val periode: Periode,
        private val ungSakErPåslått: Boolean,
        private val tidligere: List<Fnr> = emptyList(),
    ) {
        val fnr = Fnr.random()
        val utbetaldata = SokosUtbetaldataFakeClient()
        val ungSak = UngSakFakeKlient()
        var pdlKall = 0
            private set

        suspend fun hentYtelser(): Ytelser {
            val (tiltak, søknadstiltak) = ObjectMother.tiltakOgSøknadstiltak(
                søknadFraOgMed = periode.fraOgMed,
                søknadTilOgMed = periode.tilOgMed,
            )
            val service = serviceMedTiltakshistorikk(
                tiltak = tiltak,
                fødselsnumre = {
                    pdlKall++
                    Fødselsnumre(gjeldende = it, tidligere = tidligere)
                },
                sokosUtbetaldataClient = utbetaldata,
                ungSakKlient = ungSak,
                ungSakErPåslått = ungSakErPåslått,
            )
            return service.hentSaksopplysningerFraRegistre(
                fnr = fnr,
                correlationId = CorrelationId.generate(),
                tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(søknadstiltak, periode.fraOgMed.atStartOfDay()),
                aktuelleTiltaksdeltakelserForBehandlingen = listOf(tiltak.internDeltakelseId),
                sakId = SakId.random(),
                inkluderOverlappendeTiltaksdeltakelserDetErSøktOm = false,
            ).ytelser
        }
    }

    private fun lønnstilskudd(id: String, fraOgMed: LocalDate?, tilOgMed: LocalDate?) = testdeltakelse(
        id = id,
        tiltakstype = Tiltakstype.SomFratarRett(tiltakskodeFraKilden = "MIDLONTIL"),
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
    )

    private fun serviceMedTiltakshistorikk(
        tiltak: TiltaksdeltakelseIntern,
        vararg andreDeltakelser: LibsTiltaksdeltakelse,
        ytelser: Either<HttpKlientError, YtelserMedMetadata> = ingenYtelser().right(),
        arenavedtak: Either<HttpKlientError, List<ArenaTPVedtak>> = emptyList<ArenaTPVedtak>().right(),
        fødselsnumre: (Fnr) -> Fødselsnumre = { Fødselsnumre(it) },
        sokosUtbetaldataClient: SokosUtbetaldataClient = object : SokosUtbetaldataClient {
            override suspend fun hentYtelserFraUtbetaldata(
                fødselsnumre: Fødselsnumre,
                periode: Periode,
                correlationId: CorrelationId,
            ) = ytelser
        },
        ungSakKlient: UngSakKlient = UngSakFakeKlient(),
        ungSakErPåslått: Boolean = false,
        dagpengerKlient: DagpengerKlient = DagpengerFakeKlient(),
        clock: Clock = Clock.fixed(1.februar(2023).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC),
    ): HentSaksopplysingerService {
        val tiltaksdeltakerRepo = TiltaksdeltakerFakeRepo().apply {
            lagre(
                id = tiltak.internDeltakelseId,
                eksternId = tiltak.eksternDeltakelseId,
                tiltakskode = tiltak.tiltakstype.name,
                sakId = SakId.random(),
            )
        }
        return HentSaksopplysingerService(
            hentPersonopplysninger = { ObjectMother.personopplysningKjedeligFyr(fnr = it) },
            hentNåværendeOgHistoriskeFnr = { fødselsnumre(it).right() },
            tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = LibsTiltaksdeltakelser(listOf(tiltak.tilLibsDeltakelse()) + andreDeltakelser).right()

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> = emptyList<TiltaksdeltakelseMedArrangørnavn>().right()

                override suspend fun hentAlleTiltaksdeltakelser(
                    fnr: Fnr,
                    correlationId: CorrelationId,
                ) = emptyList<no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse>().right()

                override suspend fun hentTiltaksdeltakelse(
                    fnr: Fnr,
                    eksternDeltakerId: String,
                    correlationId: CorrelationId,
                ): Either<KunneIkkeHenteTiltakshistorikk, LibsTiltaksdeltakelse?> = null.right()
            },
            sokosUtbetaldataClient = sokosUtbetaldataClient,
            tiltakspengerArenaClient = object : TiltakspengerArenaClient {
                override suspend fun hentTiltakspengevedtakFraArena(
                    fnr: Fnr,
                    periode: Periode,
                    correlationId: CorrelationId,
                ) = arenavedtak

                override suspend fun hentStatistikkPerMåned(år: Int) = emptyList<ArenaStatistikkForMåned>().right()

                override suspend fun hentSisteDagMedRettEtter(etter: LocalDate) = ArenaSisteDagMedRettEtter(etter, emptyList()).right()

                override suspend fun hentUtbetalingerPerMåned(år: Int) = emptyList<ArenaUtbetalingerForMåned>().right()
            },
            ungSakKlient = ungSakKlient,
            ungSakErPåslått = ungSakErPåslått,
            dagpengerKlient = dagpengerKlient,
            clock = clock,
            tiltaksdeltakerRepo = tiltaksdeltakerRepo,
        )
    }
}

private fun ingenYtelser() = YtelserMedMetadata(ytelser = emptyList(), metadata = nonEmptyListOf(ObjectMother.httpKlientResponse(body = Unit).metadata.tilUtbetalingsoversiktMetadata(CorrelationId.generate())))
