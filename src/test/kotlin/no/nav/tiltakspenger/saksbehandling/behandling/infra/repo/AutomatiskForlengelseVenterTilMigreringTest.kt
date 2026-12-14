package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settRammebehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import org.junit.jupiter.api.Test

/**
 * Tester V292, som fjerner tidspunktet automatiske forlengelser venter til, etter at forlengelser sluttet å settes på vent.
 * Forlengelsen bygges gjennom prodstiene og settes på vent av saksbehandler, og `venter_til` settes med SQL for å etterligne en forlengelse som ble satt på vent før endringen.
 * En søknadsbehandling under automatisk behandling får samme `venter_til`, som migreringen skal la stå.
 * Migreringen oppdaterer hele tabellen og jobben tømmer hele køen, så testen kjører isolert.
 */
class AutomatiskForlengelseVenterTilMigreringTest {

    @Test
    @IsolatedDatabaseTest
    fun `fjerner venter_til for automatiske forlengelser, som jobben deretter gjenopptar og behandler`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (_, _, søknadsbehandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(tac = tac)
            val deltakelse = tac.tiltaksdeltakelse(5.januar(2025) til 5.mai(2025))
            val (sak) = iverksettSøknadsbehandling(
                tac = tac,
                tiltaksdeltakelse = deltakelse,
                innvilgelsesperioder = ObjectMother.innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
            )
            tac.oppdaterTiltaksdeltakelse(sak.fnr, deltakelse.medPeriode(tilOgMed = 30.juni(2025)))
            tac.tiltakContext.tiltaksdeltakerRepo.registrerUbehandletEndring(
                id = deltakelse.internDeltakelseId,
                sakId = sak.id,
                tidspunkt = nå(tac.clock).minusMinutes(20),
            )
            tac.behandlingContext.oppdatertTiltaksdeltakelseJobb.håndterUbehandledeEndringer()
            val forlengelse = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last()
                .shouldBeInstanceOf<Revurdering>()
            forlengelse.resultat.shouldBeInstanceOf<Revurderingsresultat.Forlengelse>()
            settRammebehandlingPåVent(tac, sak.id, forlengelse.id).shouldNotBeNull()
            // Søknadsbehandlinger under automatisk behandling settes fortsatt på vent og skal ikke røres av migreringen.
            val venterTil = 2.mai(2025).atTime(6, 0)
            tac.sessionFactory.withSession {
                it.run(
                    queryOf(
                        "update behandling set venter_til = :venter_til where id in (:forlengelse, :soknadsbehandling)",
                        mapOf("venter_til" to venterTil, "forlengelse" to forlengelse.id.toString(), "soknadsbehandling" to søknadsbehandling.id.toString()),
                    ).asUpdate,
                )
            }

            val sql = javaClass.getResource("/db/migration/V292__automatisk_forlengelse_uten_venter_til.sql")!!.readText()
            tac.sessionFactory.withSession { it.run(queryOf(sql).asExecute) }

            tac.behandlingContext.rammebehandlingRepo.hent(forlengelse.id).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
                it.ventestatus.erSattPåVent shouldBe true
                it.venterTil.shouldBeNull()
            }
            tac.behandlingContext.rammebehandlingRepo.hent(søknadsbehandling.id).venterTil shouldBe venterTil

            // Standardklokka står på 1. mai, da økonomisystemet er stengt, så jobben får en klokke i åpningstiden.
            tac.behandlingContext.delautomatiskRevurderingJobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(12, 0)))

            tac.behandlingContext.rammebehandlingRepo.hent(forlengelse.id).also {
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.ventestatus.erSattPåVent shouldBe false
                it.venterTil.shouldBeNull()
            }
        }
    }
}
