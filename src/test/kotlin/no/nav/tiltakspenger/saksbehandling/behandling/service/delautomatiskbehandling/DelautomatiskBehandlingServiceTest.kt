package no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling

import arrow.core.nonEmptyListOf
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.util.reflect.instanceOf
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.dato.november
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.libs.periodisering.tilIkkeTomPeriodisering
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaTPVedtak
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2
import no.nav.tiltakspenger.saksbehandling.barnetillegg.tilBarnMedBarnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Rammebehandlingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.settPåVent.SettRammebehandlingPåVentKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.settPåVent.settPåVent
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.dagpenger.domene.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import org.junit.jupiter.api.Test
import java.time.LocalDate

class DelautomatiskBehandlingServiceTest {
    @Test
    fun `behandleAutomatisk - behandling som kan behandles automatisk sendes til beslutning`() {
        withTestApplicationContext { tac ->
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac)
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()
            val tiltaksdeltakelse =
                behandling.saksopplysninger.tiltaksdeltakelser.find { it.internDeltakelseId == soknad.tiltak.tiltaksdeltakerId }!!
            val expectedVedtaksperiode = soknad.tiltaksdeltakelseperiodeDetErSøktOm()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            oppdatertBehandling.automatiskSaksbehandlet shouldBe true
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()

            oppdatertBehandling.antallDagerPerMeldeperiode shouldBe Periodisering(
                AntallDagerForMeldeperiode(10),
                soknad.tiltaksdeltakelseperiodeDetErSøktOm(),
            )
            oppdatertBehandling.resultat.instanceOf(Rammebehandlingsresultat.Innvilgelse::class) shouldBe true
            oppdatertBehandling.vedtaksperiode shouldBe expectedVedtaksperiode
            oppdatertBehandling.barnetillegg shouldBe Barnetillegg.utenBarnetillegg()
            oppdatertBehandling.valgteTiltaksdeltakelser shouldBe listOf(
                PeriodeMedVerdi(
                    nonEmptyListOf(tiltaksdeltakelse),
                    expectedVedtaksperiode,
                ),
            ).tilIkkeTomPeriodisering()
        }
    }

    @Test
    fun `behandleAutomatisk - søknad med barn - barnet fra søknaden får barnetillegg for hele perioden`() {
        withTestApplicationContext { tac ->
            val barn = ObjectMother.barnetilleggMedIdent(fødselsdato = 1.januar(2015))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, barnetillegg = listOf(barn))

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().also {
                it.barn shouldBe listOf(barn.tilBarnMedBarnetillegg(soknad.id))
                oppdatertBehandling.barnetilleggsperioder!!.perioderMedVerdi.toList() shouldBe listOf(
                    PeriodeMedVerdi(AntallBarn(1), oppdatertBehandling.vedtaksperiode!!),
                )
            }
        }
    }

    @Test
    fun `behandleAutomatisk - søknad med flere enn 20 barn - manuell behandling`() {
        withTestApplicationContext { tac ->
            val barn = (1..21).map { ObjectMother.barnetilleggMedIdent(fornavn = "Barn$it", fødselsdato = 1.januar(2015)) }
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, barnetillegg = barn)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SOKNAD_FOR_MANGE_BARN)
        }
    }

    @Test
    fun `behandleAutomatisk - barn som blir født og barn som fyller 16 i perioden - får barnetillegg dagene de har rett`() {
        withTestApplicationContext { tac ->
            val født = ObjectMother.barnetilleggMedIdent(fornavn = "Født", fødselsdato = 1.februar(2023))
            val fyller16 = ObjectMother.barnetilleggMedIdent(fornavn = "Fyller16", fødselsdato = 1.mars(2007))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = 1.januar(2023) til 31.mars(2023)),
                barnetillegg = listOf(født, fyller16),
            )

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
            oppdatertBehandling.vedtaksperiode shouldBe (1.januar(2023) til 31.mars(2023))
            oppdatertBehandling.barnetillegg.shouldBeInstanceOf<BarnetilleggV2>().barn shouldBe listOf(
                født.tilBarnMedBarnetillegg(soknad.id),
                fyller16.tilBarnMedBarnetillegg(soknad.id),
            )
            oppdatertBehandling.barnetilleggsperioder!!.perioderMedVerdi.toList() shouldBe listOf(
                PeriodeMedVerdi(AntallBarn(1), 1.januar(2023) til 31.januar(2023)),
                PeriodeMedVerdi(AntallBarn(2), 1.februar(2023) til 28.februar(2023)),
                PeriodeMedVerdi(AntallBarn(1), 1.mars(2023) til 31.mars(2023)),
            )
        }
    }

    @Test
    fun `behandleAutomatisk - barn som har fylt 16 før perioden - innvilges uten barnetillegg`() {
        withTestApplicationContext { tac ->
            val barn = ObjectMother.barnetilleggMedIdent(fødselsdato = 1.desember(2006))
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = 1.januar(2023) til 31.mars(2023)),
                barnetillegg = listOf(barn),
            )

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
            oppdatertBehandling.barnetillegg shouldBe Barnetillegg.utenBarnetillegg()
        }
    }

    @Test
    fun `behandleAutomatisk - behandling der deltakelsen ikke har startet settes på vent`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val innvilgelsesperiode =
                Periode(fraOgMed = iDag.plusDays(3), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = innvilgelsesperiode.fraOgMed,
                    tom = innvilgelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.VenterPåOppstart,
                ),
            )
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.venterTil shouldBe null
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            oppdatertBehandling.venterTil?.toLocalDate() shouldBe innvilgelsesperiode.fraOgMed
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe true
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
        }
    }

    @Test
    fun `behandleAutomatisk - behandling der deltakelsen ikke lenger er på vent kan gjenopptas og behandles`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val innvilgelsesperiode =
                Periode(fraOgMed = iDag.minusDays(1), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = innvilgelsesperiode.fraOgMed,
                    tom = innvilgelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.Deltar,
                ),
            )
            val kommando = SettRammebehandlingPåVentKommando(
                sakId = behandling.sakId,
                rammebehandlingId = behandling.id,
                oppdaterPåVent = false,
                begrunnelse = "Tiltaksdeltakelsen har ikke startet ennå",
                saksbehandler = AUTOMATISK_SAKSBEHANDLER,
                venterTil = innvilgelsesperiode.fraOgMed.atStartOfDay(),
                frist = null,
            )
            val behandlingPaVent = behandling.settPåVent(
                kommando = kommando,
                clock = tac.clock,
            ).getOrFail().first as Søknadsbehandling
            tac.behandlingContext.rammebehandlingRepo.lagre(behandlingPaVent)
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.venterTil shouldNotBe null
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandlingPaVent,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            oppdatertBehandling.venterTil?.toLocalDate() shouldBe null
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe false
            oppdatertBehandling.automatiskSaksbehandlet shouldBe true
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
        }
    }

    @Test
    fun `behandleAutomatisk - behandling der deltakelsen ikke lenger er på vent men har feil status og skal sendes til manuell`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val innvilgelsesperiode =
                Periode(fraOgMed = iDag.minusDays(1), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = innvilgelsesperiode.fraOgMed,
                    tom = innvilgelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.SøktInn,
                ),
            )
            val kommando = SettRammebehandlingPåVentKommando(
                sakId = behandling.sakId,
                rammebehandlingId = behandling.id,
                oppdaterPåVent = false,
                begrunnelse = "Tiltaksdeltakelsen har ikke startet ennå",
                saksbehandler = AUTOMATISK_SAKSBEHANDLER,
                venterTil = innvilgelsesperiode.fraOgMed.atStartOfDay(),
                frist = null,
            )
            val behandlingPaVent = behandling.settPåVent(
                kommando = kommando,
                clock = tac.clock,
            ).getOrFail().first as Søknadsbehandling
            tac.behandlingContext.rammebehandlingRepo.lagre(behandlingPaVent)
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.venterTil shouldNotBe null
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandlingPaVent,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.venterTil?.toLocalDate() shouldBe null
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe false
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SAKSOPPLYSNING_HAR_IKKE_DELTATT_PA_TILTAK)
        }
    }

    @Test
    fun `behandleAutomatisk - behandling var på vent og skal fortsatt vente - oppdaterer venter_til`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val iDag = LocalDate.now(clock)
            val innvilgelsesperiode =
                Periode(fraOgMed = iDag.plusDays(3), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = innvilgelsesperiode.fraOgMed,
                    tom = innvilgelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.VenterPåOppstart,
                ),
            )
            val kommando = SettRammebehandlingPåVentKommando(
                sakId = behandling.sakId,
                rammebehandlingId = behandling.id,
                oppdaterPåVent = false,
                begrunnelse = "Tiltaksdeltakelsen har ikke startet ennå",
                saksbehandler = AUTOMATISK_SAKSBEHANDLER,
                venterTil = nå(tac.clock),
                frist = null,
            )
            val behandlingPaVent = behandling.settPåVent(
                kommando = kommando,
                clock = tac.clock,
            ).getOrFail().first as Søknadsbehandling
            tac.behandlingContext.rammebehandlingRepo.lagre(behandlingPaVent)
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                it.venterTil?.toLocalDate() shouldBe 1.januar(2025)
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandlingPaVent,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            oppdatertBehandling.venterTil?.toLocalDate() shouldBe innvilgelsesperiode.fraOgMed
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe true
            oppdatertBehandling.ventestatus.ventestatusHendelser.size shouldBe 1
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
        }
    }

    @Test
    fun `behandleAutomatisk - har ikke deltatt - sendes til manuell behandling`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val innvilgelsesperiode =
                Periode(fraOgMed = iDag.minusDays(3), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = innvilgelsesperiode.fraOgMed,
                    tom = innvilgelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.Venteliste,
                ),
            )
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.venterTil shouldBe null
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SAKSOPPLYSNING_HAR_IKKE_DELTATT_PA_TILTAK)
        }
    }

    @Test
    fun `behandleAutomatisk - mangler dager per uke og tiltaket er på deltid - sendes til manuell behandling`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val tiltaksdeltakelsesperiode =
                Periode(fraOgMed = iDag.minusDays(1), tilOgMed = iDag.plusMonths(3))
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = tiltaksdeltakelsesperiode.fraOgMed,
                    tom = tiltaksdeltakelsesperiode.tilOgMed,
                    status = TiltakDeltakerstatus.Deltar,
                    dagerPrUke = null,
                    prosent = 60.0F,
                    deltidsprosentGjennomforing = 100.0,
                ),
            )
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.venterTil shouldBe null
            oppdatertBehandling.ventestatus.erSattPåVent shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SAKSOPPLYSNING_DELTIDSTILTAK_UTEN_DAGER_PER_UKE)
        }
    }

    @Test
    fun `behandleAutomatisk - mangler dager per uke men tiltaket er på heltid - sendes til beslutning`() {
        withTestApplicationContext { tac ->
            val clock = tac.clock
            val iDag = LocalDate.now(clock)
            val tiltaksdeltakelsesperiode =
                Periode(fraOgMed = iDag.minusDays(1), tilOgMed = iDag.plusMonths(3))
            val tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                fom = tiltaksdeltakelsesperiode.fraOgMed,
                tom = tiltaksdeltakelsesperiode.tilOgMed,
                status = TiltakDeltakerstatus.Deltar,
                dagerPrUke = null,
                prosent = null,
                deltidsprosentGjennomforing = 100.0,
            )
            val (_, soknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = tiltaksdeltakelse,
            )
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            }

            soknad.shouldBeInstanceOf<InnvilgbarSøknad>()

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            oppdatertBehandling.automatiskSaksbehandlet shouldBe true
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()

            oppdatertBehandling.antallDagerPerMeldeperiode shouldBe Periodisering(
                AntallDagerForMeldeperiode(10),
                soknad.tiltaksdeltakelseperiodeDetErSøktOm(),
            )
            oppdatertBehandling.resultat.instanceOf(Rammebehandlingsresultat.Innvilgelse::class) shouldBe true
            oppdatertBehandling.vedtaksperiode shouldBe tiltaksdeltakelsesperiode
            oppdatertBehandling.barnetillegg shouldBe Barnetillegg.utenBarnetillegg()
            oppdatertBehandling.valgteTiltaksdeltakelser shouldBe listOf(
                PeriodeMedVerdi(
                    nonEmptyListOf(tiltaksdeltakelse),
                    tiltaksdeltakelsesperiode,
                ),
            ).tilIkkeTomPeriodisering()
        }
    }

    @Test
    fun `behandleAutomatisk - har andre ytelser (søknad) - manuell behandling`() {
        withTestApplicationContext { tac ->
            val sak = ObjectMother.nySak()
            tac.sakContext.sakRepo.opprettSak(sak, tac.sakContext.oppdragsversjonForNyeSaker)
            val periode = Periode(fraOgMed = 1.januar(2023), tilOgMed = 31.januar(2023))
            val sakOgBehandling = ObjectMother.sakMedOpprettetAutomatiskBehandling(
                sakId = sak.id,
                fnr = sak.fnr,
                saksnummer = sak.saksnummer,
                søknad = ObjectMother.nyInnvilgbarSøknad(
                    fnr = sak.fnr,
                    sakId = sak.id,
                    saksnummer = sak.saksnummer,
                    sykepenger = Søknad.PeriodeSpm.Ja(fraOgMed = periode.fraOgMed, tilOgMed = periode.tilOgMed),
                ),
            )
            val behandling = sakOgBehandling.second
            tac.søknadContext.søknadRepo.lagre(behandling.søknad)
            tac.behandlingContext.rammebehandlingRepo.lagre(behandling)
            tac.leggTilPerson(
                fnr = sak.fnr,
                person = ObjectMother.personopplysningKjedeligFyr(sak.fnr),
                tiltaksdeltakelse = behandling.saksopplysninger.tiltaksdeltakelser.first(),
            )

            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                (it as Søknadsbehandling).søknad.sykepenger.erJa() shouldBe true
            }

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SOKNAD_HAR_ANDRE_YTELSER)
        }
    }

    @Test
    fun `behandleAutomatisk - har åpen behandling - manuell behandling`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            val tiltaksdeltakelse = tac.tiltaksdeltakelse()
            opprettSøknadsbehandlingKlarTilBehandling(tac, fnr = fnr, tiltaksdeltakelse = tiltaksdeltakelse)

            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac,
                fnr = fnr,
                tiltaksdeltakelse = tiltaksdeltakelse,
            )
            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
            }

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.ANNET_APEN_BEHANDLING)
        }
    }

    @Test
    fun `behandleAutomatisk - flere grunner til manuell behandling - manuell behandling, alle grunner ligger i listen`() {
        withTestApplicationContext { tac ->
            val sak = ObjectMother.nySak()
            tac.sakContext.sakRepo.opprettSak(sak, tac.sakContext.oppdragsversjonForNyeSaker)
            val periode = Periode(fraOgMed = 1.januar(2023), tilOgMed = 31.januar(2023))
            val sakOgBehandling = ObjectMother.sakMedOpprettetAutomatiskBehandling(
                sakId = sak.id,
                fnr = sak.fnr,
                saksnummer = sak.saksnummer,
                søknad = ObjectMother.nyInnvilgbarSøknad(
                    fnr = sak.fnr,
                    sakId = sak.id,
                    saksnummer = sak.saksnummer,
                    kvp = Søknad.PeriodeSpm.Ja(fraOgMed = periode.fraOgMed, tilOgMed = periode.tilOgMed),
                    institusjon = Søknad.PeriodeSpm.Ja(fraOgMed = periode.fraOgMed, tilOgMed = periode.tilOgMed),
                ),
            )
            val behandling = sakOgBehandling.second
            tac.søknadContext.søknadRepo.lagre(behandling.søknad)
            tac.behandlingContext.rammebehandlingRepo.lagre(behandling)
            tac.leggTilPerson(
                fnr = sak.fnr,
                person = ObjectMother.personopplysningKjedeligFyr(sak.fnr),
                tiltaksdeltakelse = behandling.saksopplysninger.tiltaksdeltakelser.first(),
            )

            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.saksbehandler shouldBe AUTOMATISK_SAKSBEHANDLER_ID
                (it as Søknadsbehandling).søknad.kvp.erJa() shouldBe true
                it.søknad.institusjon.erJa() shouldBe true
            }
            opprettSøknadsbehandlingKlarTilBehandling(tac, fnr = sak.fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling,
                CorrelationId.generate(),
            )

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.saksbehandler shouldBe null
            oppdatertBehandling.automatiskSaksbehandlet shouldBe false
            oppdatertBehandling.manueltBehandlesGrunner.size shouldBe 3
            oppdatertBehandling.manueltBehandlesGrunner.find { it == ManueltBehandlesGrunn.ANNET_APEN_BEHANDLING } shouldNotBe null
            oppdatertBehandling.manueltBehandlesGrunner.find { it == ManueltBehandlesGrunn.SOKNAD_HAR_KVP } shouldNotBe null
            oppdatertBehandling.manueltBehandlesGrunner.find { it == ManueltBehandlesGrunn.SOKNAD_INSTITUSJONSOPPHOLD } shouldNotBe null
        }
    }

    /**
     * Søknadsperioden starter 1. januar 2023, så andre ytelser, vedtak i Arena og dagpenger sjekkes fra og med 1. desember 2022.
     */
    @Test
    fun `behandleAutomatisk - har andre ytelser, vedtak i Arena og dagpenger inntil 31 dager før søknadsperioden - manuell behandling`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.november(2022) til 1.desember(2022)))),
            )
            tac.leggTilTiltakspengevedtakFraArena(
                fnr = fnr,
                vedtak = listOf(arenavedtak(fraOgMed = 1.november(2022), tilOgMed = 1.desember(2022))),
            )
            tac.leggTilDagpengeperioder(
                fnr = fnr,
                perioder = listOf(dagpengeperiode(fraOgMed = 1.november(2022), tilOgMed = 1.desember(2022))),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(
                ManueltBehandlesGrunn.SAKSOPPLYSNING_ANDRE_YTELSER,
                ManueltBehandlesGrunn.SAKSOPPLYSNING_VEDTAK_I_ARENA,
                ManueltBehandlesGrunn.SAKSOPPLYSNING_DAGPENGER,
            )
        }
    }

    @Test
    fun `behandleAutomatisk - har løpende dagpenger som startet før søknadsperioden - manuell behandling`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilDagpengeperioder(
                fnr = fnr,
                perioder = listOf(dagpengeperiode(fraOgMed = 1.november(2022), tilOgMed = null)),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe listOf(ManueltBehandlesGrunn.SAKSOPPLYSNING_DAGPENGER)
        }
    }

    @Test
    fun `behandleAutomatisk - har bare pause i dagpengene i søknadsperioden - sendes til beslutning`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilDagpengeperioder(
                fnr = fnr,
                perioder = listOf(dagpengeperiode(fraOgMed = 1.november(2022), tilOgMed = null, harRett = false)),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.saksopplysninger.dagpenger.shouldNotBeEmpty()
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
        }
    }

    @Test
    fun `behandleAutomatisk - har andre ytelser, vedtak i Arena og dagpenger mer enn 31 dager før søknadsperioden - sendes til beslutning`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.DAGPENGER, kildetekst = "Dagpenger", perioder = listOf(1.november(2022) til 30.november(2022)))),
            )
            tac.leggTilTiltakspengevedtakFraArena(
                fnr = fnr,
                vedtak = listOf(arenavedtak(fraOgMed = 1.november(2022), tilOgMed = 30.november(2022))),
            )
            tac.leggTilDagpengeperioder(
                fnr = fnr,
                perioder = listOf(dagpengeperiode(fraOgMed = 1.november(2022), tilOgMed = 30.november(2022))),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            val oppdatertBehandling = tac.behandlingContext.rammebehandlingRepo.hent(behandling.id) as Søknadsbehandling
            oppdatertBehandling.saksopplysninger.ytelser.shouldNotBeEmpty()
            oppdatertBehandling.saksopplysninger.tiltakspengevedtakFraArena.shouldNotBeEmpty()
            oppdatertBehandling.saksopplysninger.dagpenger.shouldNotBeEmpty()
            oppdatertBehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            oppdatertBehandling.manueltBehandlesGrunner shouldBe emptyList()
        }
    }

    @Test
    fun `behandleAutomatisk - har ungdomsprogramytelse - manuell behandling`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.UNGDOMSPROGRAMYTELSE, kildetekst = "Ungdomsprogram ytelse", perioder = listOf(1.januar(2023) til 31.januar(2023)))),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            (tac.behandlingContext.rammebehandlingRepo.hent(behandlingId = behandling.id) as Søknadsbehandling).also { rammebehandling ->
                rammebehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
                rammebehandling.manueltBehandlesGrunner shouldBe listOf(
                    ManueltBehandlesGrunn.SAKSOPPLYSNING_ANDRE_YTELSER,
                )
            }
        }
    }

    @Test
    fun `behandleAutomatisk - har ukjent ytelse - manuell behandling`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = listOf(Ytelse.Ukjent(kildetekst = "Økonomisk sosialhjelp", perioder = listOf(1.januar(2023) til 31.januar(2023)))),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            (tac.behandlingContext.rammebehandlingRepo.hent(behandlingId = behandling.id) as Søknadsbehandling).also { rammebehandling ->
                rammebehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
                rammebehandling.manueltBehandlesGrunner shouldBe listOf(
                    ManueltBehandlesGrunn.SAKSOPPLYSNING_ANDRE_YTELSER,
                )
            }
        }
    }

    @Test
    fun `behandleAutomatisk - har bare tiltakspenger fra utbetaldata - sendes til beslutning`() {
        withTestApplicationContext { tac ->
            val fnr = Fnr.random()
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = listOf(Ytelse.Kjent(ytelsetype = Ytelsetype.TILTAKSPENGER, kildetekst = "Tiltakspenger", perioder = listOf(1.januar(2023) til 31.januar(2023)))),
            )
            val (_, _, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac, fnr = fnr)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(behandling, CorrelationId.generate())

            (tac.behandlingContext.rammebehandlingRepo.hent(behandlingId = behandling.id) as Søknadsbehandling).also { rammebehandling ->
                rammebehandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                rammebehandling.manueltBehandlesGrunner shouldBe emptyList()
            }
        }
    }

    private fun arenavedtak(fraOgMed: LocalDate, tilOgMed: LocalDate?) = ArenaTPVedtak(
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
        rettighet = ArenaTPVedtak.Rettighet.TILTAKSPENGER,
        vedtakId = 1,
    )

    private fun dagpengeperiode(fraOgMed: LocalDate, tilOgMed: LocalDate?, harRett: Boolean = true) = Dagpengeperiode(
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
        ytelsetype = Dagpengeperiode.Ytelsetype.ORDINÆRE_DAGPENGER,
        kilde = Dagpengeperiode.Kilde.ARENA,
        harRett = harRett,
    )
}
