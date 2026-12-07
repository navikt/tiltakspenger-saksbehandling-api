package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TeamTiltakstatus
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltakstype
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.testdeltakelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentEllerOpprettSakForSystembruker
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltaksdeltakelseRelevant
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.EndretUtenOppfølging
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.GrunnLagtTilUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.IngenRelevantEndring
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.RevurderingOpprettet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak.TeamTiltakHendelseDTO
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak.TeamTiltakHendelseDTO.AvtaleStatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.hentTiltaksdeltakerEndringerForEksternId
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.util.UUID
import kotlin.reflect.KClass

/**
 * Deltakelser i tiltak som fratar rett (lønnstilskudd), som Team Tiltak melder om, og som vi i utgangspunktet ikke har lagret.
 * Meldingen kommer inn via consumeren, og jobben slår opp nå-tilstanden i (fake) tiltakshistorikk, slik det skjer i nais.
 */
class TeamTiltakTiltakSomFratarRettTest {

    @Test
    fun `overlapper med innvilgelse - lagres og gir ubestemt revurdering, som ikke får samme grunn på nytt`() {
        withTestApplicationContextAndPostgres { tac ->
            val sak = innvilgetSak(tac)
            val lønnstilskudd = lønnstilskudd(fraOgMed = 1.februar(2025), tilOgMed = 31.mars(2025))

            val medRevurdering = tac.mottaOgBehandle(sak, lønnstilskudd, forventetResultat = RevurderingOpprettet::class)

            val deltaker = tac.tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(lønnstilskudd.id.verdi).shouldNotBeNull()
            deltaker.sakId shouldBe sak.id
            medRevurdering.rammebehandlinger shouldHaveSize 2
            val revurdering = medRevurdering.rammebehandlinger.last().shouldBeInstanceOf<Revurdering>()
            revurdering.resultat shouldBe Revurderingsresultat.Ubestemt
            val grunn = revurdering.automatiskOpprettetGrunn.shouldNotBeNull()
            grunn.tiltaksdeltakerId shouldBe deltaker.id
            grunn.endring shouldBe TiltaksdeltakerEndring.HarTiltakSomFratarRett
            tac.sessionFactory.withTransactionContext { tx ->
                tac.tiltakContext.tiltakshistorikkRepo.hentSisteVerdi(deltaker.id, tx).shouldBeInstanceOf<TiltaksdeltakelseRelevant.FratarRett>()
            }

            val utenNyGrunn = tac.mottaOgBehandle(medRevurdering, lønnstilskudd, forventetResultat = IngenRelevantEndring::class)

            utenNyGrunn.rammebehandlinger shouldBe medRevurdering.rammebehandlinger
            tac.sessionFactory.hentTiltaksdeltakerEndringerForEksternId(lønnstilskudd.id.verdi) shouldHaveSize 2
        }
    }

    @Test
    fun `åpen ubestemt revurdering - nytt lønnstilskudd legges til som grunn`() {
        withTestApplicationContextAndPostgres { tac ->
            val sak = innvilgetSak(tac)
            val første = lønnstilskudd(fraOgMed = 1.februar(2025), tilOgMed = 28.februar(2025))
            val andre = lønnstilskudd(fraOgMed = 1.mars(2025), tilOgMed = 31.mars(2025))
            val medRevurdering = tac.mottaOgBehandle(sak, første, forventetResultat = RevurderingOpprettet::class)

            val oppdatertSak = tac.mottaOgBehandle(medRevurdering, andre, forventetResultat = GrunnLagtTilUbestemtRevurdering::class)

            oppdatertSak.rammebehandlinger.map { it.id } shouldBe medRevurdering.rammebehandlinger.map { it.id }
            val grunner = oppdatertSak.rammebehandlinger.last().shouldBeInstanceOf<Revurdering>().automatiskOpprettedeGrunner.shouldNotBeNull().grunner
            grunner.map { it.endring } shouldBe List(2) { TiltaksdeltakerEndring.HarTiltakSomFratarRett }
            grunner.last().tiltaksdeltakerId shouldBe tac.tiltakContext.tiltaksdeltakerRepo.hentInternId(andre.id.verdi)
        }
    }

    @Test
    fun `åpen søknadsbehandling - lagres uten å følges opp, også når den ikke overlapper med en innvilgelse`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, behandling) = opprettSøknadsbehandlingUnderBehandling(tac = tac)
            val lønnstilskudd = lønnstilskudd(fraOgMed = 1.januar(2030), tilOgMed = 31.mars(2030))

            val oppdatertSak = tac.mottaOgBehandle(sak, lønnstilskudd, forventetResultat = EndretUtenOppfølging::class)

            oppdatertSak.rammebehandlinger.map { it.id } shouldBe listOf(behandling.id)
        }
    }

    @Test
    fun `deltakelsen er avsluttet når jobben slår den opp - ingen revurdering`() {
        withTestApplicationContextAndPostgres { tac ->
            val sak = innvilgetSak(tac)
            val lønnstilskudd = lønnstilskudd(fraOgMed = 1.februar(2025), tilOgMed = 31.mars(2025))

            val oppdatertSak = tac.mottaOgBehandle(
                sak = sak,
                lønnstilskudd = lønnstilskudd,
                nåtilstand = lønnstilskudd(lønnstilskudd.id.verdi, 1.februar(2025), 31.mars(2025), TeamTiltakstatus.Type.AVSLUTTET),
                forventetResultat = IngenRelevantEndring::class,
            )

            oppdatertSak.rammebehandlinger shouldBe sak.rammebehandlinger
        }
    }

    /** Uten gyldig periode vet vi ikke når deltakelsen er, så den kan overlappe med innvilgelsen. */
    @Test
    fun `ugyldig periode regnes som overlapp`() {
        withTestApplicationContextAndPostgres { tac ->
            val sak = innvilgetSak(tac)
            val avtaleId = UUID.randomUUID().toString()

            tac.tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, melding(avtaleId, sak.fnr, fraOgMed = 1.januar(2031), tilOgMed = 1.januar(2030)))

            tac.tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(avtaleId).shouldNotBeNull().sakId shouldBe sak.id
        }
    }

    @Test
    fun `brukeren har ingen sak - lagres ikke`() {
        withTestApplicationContextAndPostgres { tac ->
            val avtaleId = UUID.randomUUID().toString()

            tac.tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, melding(avtaleId, Fnr.random(), 1.februar(2025), 31.mars(2025)))

            tac.skalIkkeVæreLagret(avtaleId)
        }
    }

    @Test
    fun `sak uten innvilgelse eller åpen behandling - lagres ikke`() {
        withTestApplicationContextAndPostgres { tac ->
            val fnr = Fnr.random()
            hentEllerOpprettSakForSystembruker(tac, fnr)
            val avtaleId = UUID.randomUUID().toString()

            tac.tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, melding(avtaleId, fnr, 1.februar(2025), 31.mars(2025)))

            tac.skalIkkeVæreLagret(avtaleId)
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["ingen overlapp", "PÅBEGYNT", "AVSLUTTET", "feilregistrert", "gir rett", "ukjent tiltakstype", "uten fnr"])
    fun `innvilget sak, men meldingen gjelder ikke en pågående deltakelse i tiltak som fratar rett som kan overlappe - lagres ikke`(tilfelle: String) {
        withTestApplicationContextAndPostgres { tac ->
            val sak = innvilgetSak(tac)
            val avtaleId = UUID.randomUUID().toString()
            val dto = hendelse(avtaleId, sak.fnr, 1.februar(2025), 31.mars(2025))
            val melding = when (tilfelle) {
                "ingen overlapp" -> dto.copy(startDato = 1.januar(2030), sluttDato = 31.mars(2030))
                "PÅBEGYNT" -> dto.copy(avtaleStatus = AvtaleStatus.PÅBEGYNT)
                "AVSLUTTET" -> dto.copy(avtaleStatus = AvtaleStatus.AVSLUTTET)
                "feilregistrert" -> dto.copy(feilregistrert = true)
                "gir rett" -> dto.copy(tiltakstype = "ARBEIDSTRENING")
                "ukjent tiltakstype" -> dto.copy(tiltakstype = null)
                "uten fnr" -> dto.copy(deltakerFnr = null)
                else -> error("Ukjent tilfelle $tilfelle")
            }

            tac.tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, serialize(melding))

            tac.skalIkkeVæreLagret(avtaleId)
        }
    }

    /** Alle meldinger på topicen leses, også de vi ikke bryr oss om, så en ny verdi i kontrakten skal ikke stoppe consumeren. */
    @Test
    fun `ukjente enumverdier og manglende felter stopper ikke consumeren`() {
        withTestApplicationContextAndPostgres { tac ->
            val avtaleId = UUID.randomUUID().toString()
            val melding = """
                {
                  "avtaleId": "$avtaleId",
                  "hendelseType": "HELT_NY_HENDELSE",
                  "avtaleStatus": "HELT_NY_STATUS",
                  "feilregistrert": false
                }
            """.trimIndent()

            tac.tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, melding)

            tac.skalIkkeVæreLagret(avtaleId)
        }
    }

    private suspend fun ApplicationTestBuilder.innvilgetSak(tac: TestApplicationContextMedPostgres): Sak {
        val tiltaksdeltakelse = tiltaksdeltakelse(
            periode = 5.januar(2025) til 5.mai(2025),
            internDeltakelseId = TiltaksdeltakerId.random(),
        )
        return iverksettSøknadsbehandling(
            tac = tac,
            fnr = Fnr.random(),
            innvilgelsesperioder = innvilgelsesperioder(tiltaksdeltakelse.lukketPeriode!!, tiltaksdeltakelse),
            tiltaksdeltakelse = tiltaksdeltakelse,
        ).first
    }

    /** Team Tiltak melder om [lønnstilskudd], og jobben behandler meldingen med [nåtilstand] fra tiltakshistorikk. */
    private suspend fun TestApplicationContextMedPostgres.mottaOgBehandle(
        sak: Sak,
        lønnstilskudd: Tiltaksdeltakelse.FratarRett,
        nåtilstand: Tiltaksdeltakelse.FratarRett = lønnstilskudd,
        forventetResultat: KClass<out TiltaksdeltakelseEndringBehandlet>,
    ): Sak {
        leggTilTiltaksdeltakelseSomFratarRett(sak.fnr, nåtilstand)
        val avtaleId = lønnstilskudd.id.verdi
        tiltaksdeltakerTeamTiltakConsumer.consume(avtaleId, melding(avtaleId, sak.fnr, lønnstilskudd.fraOgMed, lønnstilskudd.tilOgMed))
        val deltaker = tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(avtaleId).shouldNotBeNull()

        val resultat = behandlingContext.oppdatertTiltaksdeltakelseJobb.behandleDeltaker(deltaker).getOrFail()

        resultat::class shouldBe forventetResultat
        tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(avtaleId).shouldNotBeNull().sisteUbehandletEndringTidspunkt.shouldBeNull()
        return sakContext.sakRepo.hentForSakId(sak.id)!!
    }

    private fun TestApplicationContextMedPostgres.skalIkkeVæreLagret(avtaleId: String) {
        tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(avtaleId).shouldBeNull()
        sessionFactory.hentTiltaksdeltakerEndringerForEksternId(avtaleId).shouldBeEmpty()
    }

    private fun lønnstilskudd(
        fraOgMed: LocalDate,
        tilOgMed: LocalDate,
    ): Tiltaksdeltakelse.FratarRett = lønnstilskudd(UUID.randomUUID().toString(), fraOgMed, tilOgMed, TeamTiltakstatus.Type.GJENNOMFORES)

    private fun lønnstilskudd(
        id: String,
        fraOgMed: LocalDate,
        tilOgMed: LocalDate,
        status: TeamTiltakstatus.Type,
    ) = testdeltakelse(
        id = id,
        kildestatus = TeamTiltakstatus.Kjent(status),
        tiltakstype = Tiltakstype.SomFratarRett(tiltakskodeFraKilden = "MIDLERTIDIG_LONNSTILSKUDD"),
        fraOgMed = fraOgMed,
        tilOgMed = tilOgMed,
    ) as Tiltaksdeltakelse.FratarRett

    private fun hendelse(avtaleId: String, fnr: Fnr, fraOgMed: LocalDate?, tilOgMed: LocalDate?) = TeamTiltakHendelseDTO(
        avtaleId = UUID.fromString(avtaleId),
        hendelseType = TeamTiltakHendelseDTO.HendelseType.ENDRET,
        avtaleStatus = AvtaleStatus.GJENNOMFØRES,
        startDato = fraOgMed,
        sluttDato = tilOgMed,
        stillingprosent = 100.0,
        antallDagerPerUke = 5.0,
        feilregistrert = false,
        deltakerFnr = fnr.verdi,
        tiltakstype = "MIDLERTIDIG_LONNSTILSKUDD",
    )

    private fun melding(avtaleId: String, fnr: Fnr, fraOgMed: LocalDate?, tilOgMed: LocalDate?): String =
        serialize(hendelse(avtaleId, fnr, fraOgMed, tilOgMed))
}
