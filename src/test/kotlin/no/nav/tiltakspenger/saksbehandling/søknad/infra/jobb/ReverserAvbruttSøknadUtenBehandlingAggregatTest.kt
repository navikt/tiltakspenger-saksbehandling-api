package no.nav.tiltakspenger.saksbehandling.søknad.infra.jobb

import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.jobber.TaskResultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.jobber
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytRammebehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingOgAvbryt
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.underkjennForBehandlingId
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknadshendelser
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknadsutfall
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknadsutfallresultat
import no.nav.tiltakspenger.saksbehandling.søknad.infra.repo.AvbruttSøknadUtenBehandlingPostgresRepo
import org.junit.jupiter.api.Test

/**
 * En søknad avbrutt uten behandling kan ikke bygges gjennom prodstien, så testene setter avbruddet direkte i databasen.
 * Det er nettopp den historiske tilstanden jobben skal rydde opp i.
 */
class ReverserAvbruttSøknadUtenBehandlingAggregatTest {

    /**
     * Ende-til-ende: søknaden går gjennom de registrerte jobbene og rutene slik den gjør i prod.
     * Til slutt er den avbrutt gjennom en behandling, og ingen søknader står igjen å reversere.
     */
    @Test
    @IsolatedDatabaseTest
    fun `avbrutt søknad uten behandling reverseres, behandles automatisk og avbrytes gjennom behandlingen`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, søknad) = opprettSakOgSøknad(tac = tac)
            avbrytUtenBehandling(tac, søknad.id)
            val (avbruttSak, avbruttSøknad) = opprettSøknadsbehandlingOgAvbryt(tac = tac)!!
            val søknadRepo = tac.søknadContext.søknadRepo

            fun sak() = tac.sakContext.sakRepo.hentForSakId(sak.id)!!

            suspend fun kjør(navn: String) = tac.jobber(isNais = true).single { it.navn == navn }.utfør(CorrelationId.generate()) shouldBe TaskResultat.Ferdig

            søknadRepo.hentUbehandledeSøknadIder(limit = 10).shouldBeEmpty()

            kjør("saksbehandling-jobb-reverser-avbrutt-søknad-uten-behandling")

            sak().søknader.single() shouldBe (søknad as InnvilgbarSøknad).copy(avbrutt = Søknadshendelser.empty())
            hendelserSendtTilSøknadApi(tac, søknad.id) shouldBe 0
            tac.sakContext.sakRepo.hentForSakId(avbruttSak.id)!!.søknader.single() shouldBe avbruttSøknad
            søknadRepo.hentUbehandledeSøknadIder(limit = 10) shouldBe listOf(søknad.id)

            kjør("saksbehandling-jobb-opprett-søknadsbehandling-fra-søknad")
            kjør("saksbehandling-jobb-behandle-søknader")

            val behandling = sak().rammebehandlinger.single() as Søknadsbehandling
            behandling.søknad.id shouldBe søknad.id
            behandling.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING

            // Avbryt krever saksbehandlerrollen, så beslutteren sender behandlingen tilbake før en saksbehandler avbryter den.
            val beslutter = ObjectMother.beslutter()
            taRammebehandlinger(tac = tac, behandlinger = listOf(sak.id to behandling.id), saksbehandler = beslutter)
            underkjennForBehandlingId(tac = tac, sakId = sak.id, behandlingId = behandling.id, beslutter = beslutter)
            sak().rammebehandlinger.single().status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            avbrytRammebehandling(
                tac = tac,
                saksnummer = sak.saksnummer,
                sakId = sak.id,
                rammebehandlingId = behandling.id,
                begrunnelse = "Feilsendt søknad",
            )

            val avbruttGjennomBehandling = sak()
            avbruttGjennomBehandling.rammebehandlinger.single().status shouldBe Rammebehandlingsstatus.AVBRUTT
            val søknadAvbruttPåNytt = avbruttGjennomBehandling.søknader.single()
            søknadAvbruttPåNytt.avbrutt.single().begrunnelse!!.value shouldBe "Feilsendt søknad"

            kjør("saksbehandling-jobb-send-søknadsutfall-til-søknad-api")

            tac.søknadApiFakeKlient.sendteSøknadsutfall.filter { it.søknadId == søknad.id } shouldBe listOf(
                Søknadsutfall(
                    søknadId = søknad.id,
                    resultat = Søknadsutfallresultat.AVBRUTT,
                    tidspunkt = søknadAvbruttPåNytt.avbrutt.single().tidspunkt,
                    vedtakId = null,
                ),
            )

            kjør("saksbehandling-jobb-reverser-avbrutt-søknad-uten-behandling")
            kjør("saksbehandling-jobb-opprett-søknadsbehandling-fra-søknad")

            sak() shouldBe avbruttGjennomBehandling
            tac.sessionFactory.withSession {
                AvbruttSøknadUtenBehandlingPostgresRepo.hentAvbrutteSøknaderUtenBehandling(it).shouldBeEmpty()
            }
        }
    }

    @Test
    fun `lagrer ikke en søknad som fortsatt har avbrudd`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingOgAvbryt(tac = tac)!!
            val avbruttSøknad = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.søknader.single()

            shouldThrowWithMessage<IllegalArgumentException>("Søknaden ${avbruttSøknad.id} har fortsatt avbrudd") {
                tac.sessionFactory.withTransaction {
                    AvbruttSøknadUtenBehandlingPostgresRepo.lagreSøknadUtenAvbrudd(avbruttSøknad, it)
                }
            }
        }
    }

    /**
     * Oppdateringen gjelder bare søknader uten behandling.
     * Har søknaden fått en behandling siden den ble lest, skal ingenting skrives.
     */
    @Test
    fun `lagrer ikke en søknad som har en behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingOgAvbryt(tac = tac)!!
            val avbruttSøknad = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.søknader.single() as InnvilgbarSøknad
            val utenAvbrudd = avbruttSøknad.copy(avbrutt = Søknadshendelser.empty())

            shouldThrowWithMessage<IllegalStateException>("Kunne ikke fjerne avbruddet fra søknaden ${avbruttSøknad.id}") {
                tac.sessionFactory.withTransaction {
                    AvbruttSøknadUtenBehandlingPostgresRepo.lagreSøknadUtenAvbrudd(utenAvbrudd, it)
                }
            }
            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.søknader.single().erAvbrutt shouldBe true
        }
    }

    private fun avbrytUtenBehandling(tac: TestApplicationContextMedPostgres, søknadId: SøknadId) {
        tac.sessionFactory.withSession { session ->
            session.run(
                queryOf(
                    """
                        update søknad
                        set avbrutt = '[{"type": "AVBRUTT", "tidspunkt": "2025-01-02T10:00", "utførtAv": "Z123456", "begrunnelse": "Feilsendt søknad"}]'::jsonb,
                            hendelser_sendt_til_soknad_api = 1
                        where id = :id
                    """.trimIndent(),
                    mapOf("id" to søknadId.toString()),
                ).asUpdate,
            )
        }
    }

    private fun hendelserSendtTilSøknadApi(tac: TestApplicationContextMedPostgres, søknadId: SøknadId): Int =
        tac.sessionFactory.withSession { session ->
            session.run(
                queryOf(
                    "select hendelser_sendt_til_soknad_api from søknad where id = :id",
                    mapOf("id" to søknadId.toString()),
                ).map { it.int("hendelser_sendt_til_soknad_api") }.asSingle,
            )!!
        }
}
