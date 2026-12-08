package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.opprett

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldeperiodebehandlingType
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettOmgjøringInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import org.junit.jupiter.api.Test

class OpprettMeldekortbehandlingTest {
    @Test
    fun `kan opprette meldekortbehandling`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )
            val førsteMeldeperiode = sak.meldeperiodeKjeder.sisteMeldeperiodePerKjede.first()
            val (oppdatertSak) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteMeldeperiode.kjedeId,
            )!!

            oppdatertSak.meldekortbehandlinger.single().meldeperioder!!.single().meldeperiode shouldBe førsteMeldeperiode
        }
    }

    @Test
    fun `ny meldekortbehandling journalfører vedtaksbrevet som standard, men sender det ikke`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )
            val (oppdatertSak) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.sisteMeldeperiodePerKjede.first().kjedeId,
            )!!

            val meldekortbehandling = oppdatertSak.meldekortbehandlinger.single()
            meldekortbehandling.skalJournalføreVedtaksbrev shouldBe true
            meldekortbehandling.skalDistribuereVedtaksbrev shouldBe false
        }
    }

    @Test
    fun `kan opprette meldekortbehandling for meldeperiode som ikke gir rett`() {
        // 1. Iverksetter innvilget søknadsbehandling for jan 2025
        // 2. Iverksetter omgjøring som opphører alt bortsett fra 1. jan 2025
        withTestApplicationContext { tac ->
            val innvilgelsesperiodeSøknadsbehandling: Periode = 1 til 31.januar(2025)
            val innvilgelsesperiodeOmgjøring: Periode = 1 til 1.januar(2025)

            val (sak, _, rammevedtakSøknadsbehandling, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiodeSøknadsbehandling),
            )
            val (oppdatertSak) = this.iverksettOmgjøringInnvilgelse(
                tac = tac,
                sakId = sak.id,
                rammevedtakIdSomOmgjøres = rammevedtakSøknadsbehandling.id,
                innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiodeOmgjøring),
            )
            oppdatertSak.meldeperiodeKjeder.size shouldBe 3
            oppdatertSak.meldeperiodeKjeder[0].last().antallDagerSomGirRett shouldBe 1
            oppdatertSak.meldeperiodeKjeder[1].last().antallDagerSomGirRett shouldBe 0
            oppdatertSak.meldeperiodeKjeder[2].last().antallDagerSomGirRett shouldBe 0

            val andreMeldeperiode = sak.meldeperiodeKjeder.sisteMeldeperiodePerKjede[1]

            opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = andreMeldeperiode.kjedeId,
            )
        }
    }

    @Test
    fun `kan ikke opprette flere åpne meldekortbehandlinger på samme kjede`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )
            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId

            opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!

            opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "kjede_er_under_behandling" },
            )

            val sakEtter = tac.sakContext.sakRepo.hentForSakId(sak.id)!!
            sakEtter.meldekortbehandlinger.size shouldBe 1
            sakEtter.meldekortbehandlinger.åpneMeldekortbehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `kan opprette meldekortbehandling på senere kjede før første kjede er behandlet`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            sak.meldeperiodeKjeder.size shouldBe 3
            val andreKjede = sak.meldeperiodeKjeder[1]

            val (oppdatertSak) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = andreKjede.kjedeId,
            )!!

            oppdatertSak.meldekortbehandlinger.single().kjedeIder.single() shouldBe andreKjede.kjedeId
        }
    }

    @Test
    fun `kan opprette behandling for meldeperiode uten rett dersom det finnes et ubehandlet brukers-meldekort`() {
        withTestApplicationContext { tac ->
            val innvilgelsesperiode: Periode = 1 til 31.januar(2025)
            val (sak, _, rammevedtak, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiode),
            )
            val førsteKjede = sak.meldeperiodeKjeder.first()
            val førsteMeldeperiode = førsteKjede.hentSisteMeldeperiode()

            // Send brukers meldekort på første kjede mens den fortsatt gir rett
            mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = førsteMeldeperiode.id,
                sakId = sak.id,
                dager = førsteMeldeperiode.tilUtfyltFraBruker(),
            )

            // Omgjør slik at kun andre kjede beholder rett (første kjede mister all rett)
            val andreKjedePeriode = sak.meldeperiodeKjeder[1].periode
            this.iverksettOmgjøringInnvilgelse(
                tac = tac,
                sakId = sak.id,
                rammevedtakIdSomOmgjøres = rammevedtak.id,
                innvilgelsesperioder = innvilgelsesperioder(andreKjedePeriode),
            )

            val (oppdatertSak, meldekortbehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteKjede.kjedeId,
            )!!

            meldekortbehandling.meldeperioder!!.first().kjedeId shouldBe førsteKjede.kjedeId
            meldekortbehandling.meldeperioder!!.first().meldeperiode.ingenDagerGirRett shouldBe true
            oppdatertSak.meldekortbehandlinger.single() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `kan avbryte to påfølgende kjeder uten rett`() {
        withTestApplicationContext { tac ->
            val innvilgelsesperiode: Periode = 1 til 31.januar(2025)
            val (sak, _, rammevedtak, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(innvilgelsesperiode),
            )
            sak.meldeperiodeKjeder.size shouldBe 3
            val førsteKjede = sak.meldeperiodeKjeder[0]
            val andreKjede = sak.meldeperiodeKjeder[1]
            val førsteMeldeperiode = førsteKjede.hentSisteMeldeperiode()
            val andreMeldeperiode = andreKjede.hentSisteMeldeperiode()

            // 1. Brukers meldekort på begge kjeder mens de fortsatt gir rett, og omgjøring fjerner all rett fra de to første kjedene
            mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = førsteMeldeperiode.id,
                sakId = sak.id,
                dager = førsteMeldeperiode.tilUtfyltFraBruker(),
            )
            mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = andreMeldeperiode.id,
                sakId = sak.id,
                dager = andreMeldeperiode.tilUtfyltFraBruker(),
            )
            this.iverksettOmgjøringInnvilgelse(
                tac = tac,
                sakId = sak.id,
                rammevedtakIdSomOmgjøres = rammevedtak.id,
                innvilgelsesperioder = innvilgelsesperioder(27 til 31.januar(2025)),
            )

            // 2. Opprett behandling på første kjede og avbryt den
            val (_, førsteBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteKjede.kjedeId,
            )!!
            val (sakEtterAvbryt, avbruttBehandling, _) = avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = førsteBehandling.id,
            )!!
            avbruttBehandling.erAvbrutt shouldBe true
            sakEtterAvbryt.meldekortbehandlinger.single() shouldBe avbruttBehandling

            // 3. Nå skal det være mulig å opprette behandling på andre kjede
            val (_, andreBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = andreKjede.kjedeId,
            )!!
            andreBehandling.meldeperioder!!.first().kjedeId shouldBe andreKjede.kjedeId
            andreBehandling.meldeperioder!!.first().meldeperiode.ingenDagerGirRett shouldBe true
        }
    }

    @Test
    fun `kan opprette meldekortbehandling for flere kjeder`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            sak.meldeperiodeKjeder.size shouldBe 3
            val førsteKjede = sak.meldeperiodeKjeder[0]
            val andreKjede = sak.meldeperiodeKjeder[1]

            val (oppdatertSak, meldekortbehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                // Sender i omvendt rekkefølge for å verifisere at meldeperiodene sorteres.
                kjedeIder = listOf(andreKjede.kjedeId, førsteKjede.kjedeId),
            )!!

            meldekortbehandling.meldeperioder!!.map { it.kjedeId } shouldBe listOf(
                førsteKjede.kjedeId,
                andreKjede.kjedeId,
            )
            meldekortbehandling.meldeperioder!!.map { it.type } shouldBe listOf(
                MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
                MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
            )
            oppdatertSak.meldekortbehandlinger.single() shouldBe meldekortbehandling
        }
    }

    @Test
    fun `feiler dersom samme kjede sendes inn flere ganger`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )
            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId

            opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = listOf(kjedeId, kjedeId),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "duplikate_kjeder" },
            )

            tac.sakContext.sakRepo.hentForSakId(sak.id)!!.meldekortbehandlinger.size shouldBe 0
        }
    }

    @Test
    fun `kan opprette og lagre meldekortbehandling uten meldeperioder`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )

            val (_, opprettet, json) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = emptyList(),
            )!!

            json.get("periode").isNull shouldBe true
            json.get("meldeperioder").size() shouldBe 0
            opprettet.meldeperioder shouldBe null
            opprettet.periode shouldBe null

            val (_, lagret) = oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = opprettet.id,
                meldeperioder = emptyList(),
            )!!

            lagret.meldeperioder shouldBe null
            lagret.beregning shouldBe null
            lagret.simulering shouldBe null
            tac.meldekortContext.meldekortbehandlingRepo.hent(opprettet.id)!!.meldeperioder shouldBe null
        }
    }

    @Test
    fun `kan avbryte meldekortbehandling uten meldeperioder`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2025) til 10.april(2025)),
            )

            val (_, opprettet, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = emptyList(),
            )!!

            val (_, avbrutt, _) = avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = opprettet.id,
            )!!

            avbrutt.status shouldBe MeldekortbehandlingStatus.AVBRUTT
            avbrutt.meldeperioder shouldBe null
            tac.meldekortContext.meldekortbehandlingRepo.hent(opprettet.id)!!.status shouldBe MeldekortbehandlingStatus.AVBRUTT
        }
    }
}
