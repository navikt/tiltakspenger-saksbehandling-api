package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingStans
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import org.junit.jupiter.api.Test

/**
 * Aggregat-test for de to køene på rammebehandling, jf. testtaksonomien i `AGENTS.md`.
 *
 * Begge spørringene velger ut på tvers av alle saker og sorterer eldst først (`order by b.opprettet`).
 * Testene bygger flere saker og asserter hele køen, uten å filtrere på `sakId`.
 */
class RammebehandlingAggregatTest {

    /**
     * Køen for delautomatisk behandling har tre kriterier: behandlingstypen, statusen `UNDER_AUTOMATISK_BEHANDLING`, og at behandlingen ikke venter på noe.
     * Alle tre asserteres her; jobben som konsumerer køen testes for seg i `DelautomatiskSøknadsbehandlingJobbTest`.
     */
    @Test
    @IsolatedDatabaseTest
    fun `automatisk-køen tar kun søknadsbehandlinger under automatisk behandling som ikke venter, sorterer eldst først og respekterer limit`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (_, _, eldst) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)
            val (_, _, nyest) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)
            // Kandidaten som skal falle utenfor på status: manuell behandling sendt til beslutning.
            sendSøknadsbehandlingTilBeslutning(tac = tac)

            val repo = tac.behandlingContext.rammebehandlingRepo

            repo.hentAutomatiskeSoknadsbehandlingIder(limit = 10) shouldBe listOf(eldst.id, nyest.id)

            // Limit batcher fra toppen av køen, så den eldste behandlingen kommer først og ingen kan sulte.
            repo.hentAutomatiskeSoknadsbehandlingIder(limit = 1) shouldBe listOf(eldst.id)

            // Tiltaket starter fram i tid, så den automatiske behandlingen settes på vent og faller ut av køen til `venter_til` har passert.
            val (_, _, venter) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
                tac = tac,
                tiltaksdeltakelse = ObjectMother.tiltaksdeltakelseTac(
                    fom = 1.januar(2100),
                    tom = 31.januar(2100),
                ),
            )
            repo.hentAutomatiskeSoknadsbehandlingIder(limit = 10) shouldBe listOf(eldst.id, nyest.id, venter.id)

            tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
                behandling = venter,
                correlationId = CorrelationId.generate(),
            )

            repo.hentAutomatiskeSoknadsbehandlingIder(limit = 10) shouldBe listOf(eldst.id, nyest.id)
        }
    }

    /**
     * Køen for automatiske revurderinger har to kriterier: behandlingstypen revurdering og statusen `UNDER_AUTOMATISK_BEHANDLING`.
     * Den rommer både stans og forlengelse, som opprettes av jobben for endringer i tiltaksdeltakelse.
     * Revurderinger settes ikke lenger på vent til et tidspunkt, så `venter_til` filtreres ikke bort.
     * Jobben som konsumerer køen testes i `DelautomatiskStansServiceTest` og `DelautomatiskForlengelseServiceTest`, og åpningstiden i `DelautomatiskRevurderingJobbTest`.
     */
    @Test
    @IsolatedDatabaseTest
    fun `revurderingskøen tar kun revurderinger under automatisk behandling, sorterer eldst først og respekterer limit`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val eldst = opprettAutomatiskRevurdering(tac) { it.medPeriode(tilOgMed = 20.april(2025)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt) }
            val nyest = opprettAutomatiskRevurdering(tac) { it.medPeriode(tilOgMed = 30.juni(2025)) }
            // Kandidatene som skal falle utenfor på type og status: søknadsbehandling under automatisk behandling og manuelt opprettet stans.
            opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)
            val (manuellSak) = iverksettSøknadsbehandling(tac = tac)
            startRevurderingStans(tac, manuellSak.id).shouldNotBeNull()

            val repo = tac.behandlingContext.rammebehandlingRepo

            repo.hentAutomatiskeRevurderingIder(limit = 10) shouldBe listOf(eldst.id, nyest.id)
            repo.hentAutomatiskeRevurderingIder(limit = 1) shouldBe listOf(eldst.id)

            // En forlengelse som ble satt på vent før forlengelser sluttet å vente, skal fortsatt hentes.
            tac.sessionFactory.withSession {
                it.run(
                    queryOf(
                        "update behandling set venter_til = :venter_til where id = :id",
                        mapOf("venter_til" to 1.juni(2025).atStartOfDay(), "id" to nyest.id.toString()),
                    ).asUpdate,
                )
            }
            repo.hentAutomatiskeRevurderingIder(limit = 10) shouldBe listOf(eldst.id, nyest.id)

            // Standardklokka står på 1. mai, da økonomisystemet er stengt, så jobben får en klokke i åpningstiden.
            tac.behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(12, 0)))

            repo.hentAutomatiskeRevurderingIder(limit = 10).shouldBeEmpty()
            tac.sakContext.sakRepo.hentForSakId(eldst.sakId)!!.hentRammebehandling(eldst.id)!!.status shouldBe
                Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            tac.sakContext.sakRepo.hentForSakId(nyest.sakId)!!.hentRammebehandling(nyest.id)!!.status shouldBe
                Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
            eldst.resultat.shouldBeInstanceOf<Revurderingsresultat.Stans>()
            nyest.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
        }
    }

    /**
     * Iverksetter en innvilgelse og lar jobben for endringer i tiltaksdeltakelse opprette en automatisk revurdering når deltakelsen endres til [nåtilstand].
     */
    private suspend fun ApplicationTestBuilder.opprettAutomatiskRevurdering(
        tac: TestApplicationContextMedPostgres,
        nåtilstand: (TiltaksdeltakelseIntern) -> TiltaksdeltakelseIntern,
    ): Rammebehandling {
        val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = ObjectMother.innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
        )
        tac.oppdaterTiltaksdeltakelse(sak.fnr, nåtilstand(deltakelse))
        tac.tiltakContext.tiltaksdeltakerRepo.registrerUbehandletEndring(
            id = deltakelse.internDeltakelseId,
            sakId = sak.id,
            tidspunkt = nå(tac.clock).minusMinutes(20),
        )
        tac.behandlingContext.oppdatertTiltaksdeltakelseJobb.håndterUbehandledeEndringer()
        return tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last()
            .also { it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING }
    }

    /**
     * Datadelingskøen krever at saken selv er sendt til datadeling.
     * Jobben deler sakene før behandlingene i samme kjøring, så ett kall til [no.nav.tiltakspenger.saksbehandling.datadeling.infra.jobb.SendTilDatadelingJobb.send] dekker begge stegene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `datadelingskøen er tom til saken er delt, sorterer eldst først, og tømmes når behandlingen er sendt`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (_, _, _, _) = iverksettSøknadsbehandling(tac = tac, innvilgelsesperioder = ObjectMother.innvilgelsesperioder(1.til(31.januar(2024))))
            iverksettSøknadsbehandling(tac = tac)

            val repo = tac.behandlingContext.rammebehandlingRepo

            // Ingen av sakene er delt ennå, så køen er tom selv om behandlingene er iverksatt.
            repo.hentBehandlingerTilDatadeling(limit = 10).shouldBeEmpty()

            tac.datadelingContext.sendTilDatadelingJobb.send()

            tac.datadelingFakeKlient.sendteBehandlinger.toList().size shouldBe 2

            // Sendte behandlinger forlater køen, så en ny jobbkjøring ikke sender dem på nytt.
            repo.hentBehandlingerTilDatadeling(limit = 10).shouldBeEmpty()
        }
    }
}
