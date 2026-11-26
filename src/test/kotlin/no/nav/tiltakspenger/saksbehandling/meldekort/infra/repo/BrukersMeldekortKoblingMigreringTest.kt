package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.server.testing.ApplicationTestBuilder
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilOppdatertMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test

/**
 * Tester V287, som knytter manuelle meldekortbehandlingene fra før koblingene ble innført til meldekortene fra bruker de behandlet.
 * Tester også V288, som markerer meldekortene som behandlet av de iverksatte og avbrutte behandlingene de er knyttet til.
 * Og V289, som markerer korrigeringene den gamle benk-regelen feilaktig regnet som behandlet, til etterkontroll.
 * Tilstanden bygges gjennom prodstiene, og koblingene og markeringene fjernes etterpå med SQL for å etterligne data fra før de ble innført.
 * Migreringene oppdaterer hele tabeller, så testene kjører isolert.
 */
class BrukersMeldekortKoblingMigreringTest {

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortene mottatt før behandlingen ble sendt til beslutning, som ikke er behandlet tidligere`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val førsteKjede = sak.meldeperiodeKjeder[0].kjedeId
            val andreKjede = sak.meldeperiodeKjeder[1].kjedeId
            val førsteMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val andreMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 1)

            val (_, førsteBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = listOf(førsteKjede, andreKjede),
            )!!
            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = førsteBehandling.id,
                meldeperioder = sak.meldeperiodeKjeder.take(2).map {
                    it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
                },
            )!!
            val mottattFørSendingTilBeslutning = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            sendMeldekortbehandlingTilBeslutning(tac = tac, sakId = sak.id, meldekortId = førsteBehandling.id)!!
            val mottattFørIverksettelse = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            taMeldekortbehanding(
                tac = tac,
                sakId = sak.id,
                meldekortId = førsteBehandling.id,
                saksbehandlerEllerBeslutter = ObjectMother.beslutter("beslutter"),
            )!!
            iverksettMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = førsteBehandling.id)!!

            val (_, _, korrigering) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteKjede,
            )!!
            val ubehandlet = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            tac.fjernKoblinger(førsteBehandling.id)
            tac.fjernKoblinger(korrigering.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            val forventetFørste = mapOf(
                førsteKjede to listOf(førsteMeldekort.id, mottattFørSendingTilBeslutning.id),
                andreKjede to listOf(andreMeldekort.id),
            )
            val forventetKorrigering = mapOf(førsteKjede to listOf(mottattFørIverksettelse.id))
            val forventetBehandlingId = mapOf(
                førsteMeldekort.id to førsteBehandling.id,
                andreMeldekort.id to førsteBehandling.id,
                mottattFørSendingTilBeslutning.id to førsteBehandling.id,
                mottattFørIverksettelse.id to korrigering.id,
                ubehandlet.id to null,
            )
            tac.hentKoblinger(førsteBehandling.id) shouldBe forventetFørste
            tac.hentKoblinger(korrigering.id) shouldBe forventetKorrigering
            tac.hentBehandlingId(forventetBehandlingId.keys) shouldBe forventetBehandlingId

            // Meldekortet mottatt etter korrigeringen er ikke behandlet, og migreringene endrer ingenting når de kjøres på nytt.
            tac.kjørMigrering()
            tac.hentKoblinger(førsteBehandling.id) shouldBe forventetFørste
            tac.hentKoblinger(korrigering.id) shouldBe forventetKorrigering
            tac.hentBehandlingId(forventetBehandlingId.keys) shouldBe forventetBehandlingId
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `beholder eksisterende koblinger, hopper over automatiske behandlinger, og knytter avbrutte og åpne behandlinger til meldekortene mottatt før de sist ble endret`() {
        // Automatisk behandling krever en hverdag innenfor økonomisystemets åpningstider.
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak, automatiskBehandletMeldekort) = this.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk(tac)
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val automatiskBehandling = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()

            val korrigertMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, avbruttBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            avbrytMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = avbruttBehandling.id)!!

            val mottattFørLagring = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, åpenBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            val mottattEtterLagring = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            tac.fjernKoblinger(avbruttBehandling.id)
            tac.fjernKoblinger(åpenBehandling.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            tac.hentKoblinger(automatiskBehandling.id) shouldBe mapOf(kjedeId to listOf(automatiskBehandletMeldekort.id))
            tac.hentKoblinger(avbruttBehandling.id) shouldBe mapOf(kjedeId to listOf(korrigertMeldekort.id))
            // Meldekortet mottatt etter at den åpne behandlingen sist ble endret, kan ikke saksbehandler ha sett, og knyttes ikke.
            tac.hentKoblinger(åpenBehandling.id) shouldBe mapOf(kjedeId to listOf(mottattFørLagring.id))
            // Den avbrutte behandlingen markerer meldekortene sine som behandlet, mens den åpne ikke gjør det.
            val meldekortIder = listOf(automatiskBehandletMeldekort.id, korrigertMeldekort.id, mottattFørLagring.id, mottattEtterLagring.id)
            tac.hentBehandlingId(meldekortIder) shouldBe mapOf(
                automatiskBehandletMeldekort.id to automatiskBehandling.id,
                korrigertMeldekort.id to avbruttBehandling.id,
                mottattFørLagring.id to null,
                mottattEtterLagring.id to null,
            )
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `knytter en avbrutt behandling til meldekortene mottatt før den ble avbrutt, som ikke er behandlet tidligere`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val førsteMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, _, førsteBehandling) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!

            val korrigertMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, avbruttBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            sendMeldekortbehandlingTilBeslutning(tac = tac, sakId = sak.id, meldekortId = avbruttBehandling.id)!!
            // Appen nuller tidspunktet for sendingen ved avbrytelse, så migreringen kan bare bruke avbrytelsestidspunktet.
            val mottattEtterSending = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            avbrytMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = avbruttBehandling.id)!!
            val mottattEtterAvbrytelse = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            tac.fjernKoblinger(førsteBehandling.id)
            tac.fjernKoblinger(avbruttBehandling.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            tac.hentKoblinger(førsteBehandling.id) shouldBe mapOf(kjedeId to listOf(førsteMeldekort.id))
            tac.hentKoblinger(avbruttBehandling.id) shouldBe mapOf(kjedeId to listOf(korrigertMeldekort.id, mottattEtterSending.id))
            tac.hentBehandlingId(listOf(førsteMeldekort.id, korrigertMeldekort.id, mottattEtterSending.id, mottattEtterAvbrytelse.id)) shouldBe mapOf(
                førsteMeldekort.id to førsteBehandling.id,
                korrigertMeldekort.id to avbruttBehandling.id,
                mottattEtterSending.id to avbruttBehandling.id,
                mottattEtterAvbrytelse.id to null,
            )
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `knytter en behandling som ble avbrutt av en stans før avbrytelsen ble lagret, til meldekortene mottatt før den sist ble endret`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(tac = tac)
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val brukersMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, avbruttBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            iverksettRevurderingStans(tac = tac, sakId = sak.id)

            tac.fjernKoblinger(avbruttBehandling.id)
            tac.fjernAvbrutt(avbruttBehandling.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            tac.hentKoblinger(avbruttBehandling.id) shouldBe mapOf(kjedeId to listOf(brukersMeldekort.id))
            tac.hentBehandlingId(listOf(brukersMeldekort.id)) shouldBe mapOf(brukersMeldekort.id to avbruttBehandling.id)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til behandlingen som avsluttet kjeden først, også når en eldre åpen behandling er utvidet med kjeden`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val førsteKjede = sak.meldeperiodeKjeder[0].kjedeId
            val andreKjede = sak.meldeperiodeKjeder[1].kjedeId

            // Den eldste behandlingen er åpen mens en nyere behandling av andre kjede opprettes og iverksettes.
            val (_, eldsteBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteKjede,
            )!!
            val behandletAvNyeste = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 1)
            val (_, _, nyesteBehandling) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = andreKjede,
            )!!
            val mottattEtterNyeste = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 1)
            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = eldsteBehandling.id,
                meldeperioder = sak.meldeperiodeKjeder.take(2).map {
                    it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
                },
            )!!

            tac.fjernKoblinger(eldsteBehandling.id)
            tac.fjernKoblinger(nyesteBehandling.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            tac.hentKoblinger(nyesteBehandling.id) shouldBe mapOf(andreKjede to listOf(behandletAvNyeste.id))
            tac.hentKoblinger(eldsteBehandling.id) shouldBe mapOf(
                førsteKjede to emptyList(),
                andreKjede to listOf(mottattEtterNyeste.id),
            )
            tac.hentBehandlingId(listOf(behandletAvNyeste.id, mottattEtterNyeste.id)) shouldBe mapOf(
                behandletAvNyeste.id to nyesteBehandling.id,
                mottattEtterNyeste.id to null,
            )
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `markerer korrigeringen mottatt før den automatiske behandlingen av en tidligere innsending ble iverksatt, til etterkontroll`() {
        // Automatisk behandling krever en hverdag innenfor økonomisystemets åpningstider.
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak, automatiskBehandletMeldekort) = this.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk(tac)
            val automatiskBehandling = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
            val korrigering = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            tac.settBehandlesManuelt(korrigering.id)
            val mottattEtterIverksettelse = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            // Etterligner feilen: korrigeringen kom inn mens jobben var stengt, og den automatiske behandlingen ble iverksatt etterpå.
            tac.settIverksattTidspunktMellom(automatiskBehandling.id, korrigering.id, mottattEtterIverksettelse.id)

            tac.kjørMigrering()

            val forventet = mapOf(
                automatiskBehandletMeldekort.id to false,
                korrigering.id to true,
                mottattEtterIverksettelse.id to false,
            )
            tac.hentTilEtterkontroll(forventet.keys) shouldBe forventet

            tac.kjørMigrering()
            tac.hentTilEtterkontroll(forventet.keys) shouldBe forventet
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `markerer ikke korrigeringen til etterkontroll når den er knyttet til en åpen behandling`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak, _) = this.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk(tac)
            val automatiskBehandling = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
            val korrigering = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            tac.settBehandlesManuelt(korrigering.id)
            opprettMeldekortbehandlingForSakId(tac = tac, sakId = sak.id, kjedeId = sak.meldeperiodeKjeder[0].kjedeId)!!
            val mottattEtterOpprettelse = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            tac.settIverksattTidspunktMellom(automatiskBehandling.id, korrigering.id, mottattEtterOpprettelse.id)

            tac.kjørMigrering()

            tac.hentTilEtterkontroll(listOf(korrigering.id)) shouldBe mapOf(korrigering.id to false)
        }
    }

    /**
     * Korrigeringen kunne ikke behandles automatisk, og en nyere innsending ble behandlet automatisk og erstattet den.
     * Den manuelle behandlingen etterpå tok derfor ikke med korrigeringen.
     * Migreringene skal verken knytte den til den manuelle behandlingen eller markere den til etterkontroll.
     */
    @Test
    @IsolatedDatabaseTest
    fun `knytter ikke og markerer ikke et meldekort som er erstattet av en nyere, automatisk behandlet innsending`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak, _) = this.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk(tac)
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val førsteAutomatiske = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
            val erstattet = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            tac.settBehandlesManuelt(erstattet.id)
            val nyere = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            // Jobben venter til den forrige utbetalingen på saken er kvittert ut.
            tac.utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()
            tac.utbetalingContext.oppdaterUtbetalingsstatusJobb.oppdaterUtbetalingsstatus()
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val nyereAutomatiske = tac.hentBehandlingId(listOf(nyere.id))[nyere.id].shouldNotBeNull()
            tac.knyttKunTilGrunnlaget(nyereAutomatiske, nyere.id)
            val (_, _, manuell) = opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjedeId)!!
            // Etterligner at korrigeringen kom inn mens jobben var stengt, slik at den ellers ville blitt markert til etterkontroll.
            tac.settIverksattTidspunktMellom(førsteAutomatiske.id, erstattet.id, nyere.id)

            tac.fjernKoblinger(manuell.id)
            tac.fjernMarkeringer()
            tac.kjørMigrering()

            tac.hentKoblinger(manuell.id) shouldBe mapOf(kjedeId to emptyList())
            tac.hentBehandlingId(listOf(erstattet.id, nyere.id)).let {
                it[erstattet.id] shouldBe null
                it[nyere.id] shouldNotBe null
            }
            tac.hentTilEtterkontroll(listOf(erstattet.id)) shouldBe mapOf(erstattet.id to false)
        }
    }

    private fun TestApplicationContextMedPostgres.kjørMigrering() {
        listOf(
            "/db/migration/V287__meldekortbehandling_knytt_brukers_meldekort.sql",
            "/db/migration/V288__meldekort_bruker_behandling_id.sql",
            "/db/migration/V289__meldekort_bruker_til_etterkontroll.sql",
        ).forEach { migrering ->
            val sql = javaClass.getResource(migrering)!!.readText()
            (sessionFactory as PostgresSessionFactory).withSession { session ->
                session.run(queryOf(sql).asExecute)
            }
        }
    }

    /**
     * Setter iverksettelsestidspunktet midt mellom når de to meldekortene ble mottatt.
     */
    private fun TestApplicationContextMedPostgres.settIverksattTidspunktMellom(
        meldekortbehandlingId: MeldekortId,
        før: MeldekortId,
        etter: MeldekortId,
    ) {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(
                queryOf(
                    """
                    update meldekortbehandling
                    set iverksatt_tidspunkt = (
                        select min(mottatt) + (max(mottatt) - min(mottatt)) / 2
                        from meldekort_bruker
                        where id in (:for, :etter)
                    )
                    where id = :id
                    """,
                    mapOf("id" to meldekortbehandlingId.toString(), "for" to før.toString(), "etter" to etter.toString()),
                ).asUpdate,
            )
        }
    }

    private fun TestApplicationContextMedPostgres.hentTilEtterkontroll(meldekortIder: Collection<MeldekortId>): Map<MeldekortId, Boolean> =
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            meldekortIder.associateWith { meldekortId ->
                session.run(
                    queryOf(
                        "select til_etterkontroll from meldekort_bruker where id = :id",
                        mapOf("id" to meldekortId.toString()),
                    ).map { it.boolean("til_etterkontroll") }.asSingle,
                )!!
            }
        }

    /**
     * Ruta tar imot meldekortet med behandlesAutomatisk = true, og jobben setter det til false når meldekortet ikke kan behandles automatisk.
     */
    private fun TestApplicationContextMedPostgres.settBehandlesManuelt(meldekortId: MeldekortId) {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(
                queryOf(
                    "update meldekort_bruker set behandles_automatisk = false where id = :id",
                    mapOf("id" to meldekortId.toString()),
                ).asUpdate,
            )
        }
    }

    private fun TestApplicationContextMedPostgres.fjernMarkeringer() {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(queryOf("update meldekort_bruker set behandling_id = null").asUpdate)
        }
    }

    /**
     * Rammeiverksettelsen lagret tidligere ikke avbrytelsen når en stans avbrøt en åpen meldekortbehandling.
     */
    private fun TestApplicationContextMedPostgres.fjernAvbrutt(meldekortbehandlingId: MeldekortId) {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(
                queryOf(
                    "update meldekortbehandling set avbrutt = null where id = :id",
                    mapOf("id" to meldekortbehandlingId.toString()),
                ).asUpdate,
            )
        }
    }

    private fun TestApplicationContext.hentBehandlingId(meldekortIder: Collection<MeldekortId>): Map<MeldekortId, MeldekortId?> =
        meldekortIder.associateWith { meldekortContext.brukersMeldekortRepo.hentForMeldekortId(it)!!.behandlingId }

    private fun TestApplicationContextMedPostgres.fjernKoblinger(meldekortbehandlingId: MeldekortId) {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(
                queryOf(
                    """
                    update meldekortbehandling
                    set meldeperioder = (
                        select jsonb_agg(meldeperiode || '{"brukersMeldekortIder": []}'::jsonb order by ordinalitet)
                        from jsonb_array_elements(meldeperioder) with ordinality as t(meldeperiode, ordinalitet)
                    )
                    where id = :id
                    """,
                    mapOf("id" to meldekortbehandlingId.toString()),
                ).asUpdate,
            )
        }
    }

    /**
     * Før koblingene ble innført, behandlet en automatisk behandling bare meldekortet som var grunnlaget for den.
     * Nå knyttes den også til eldre ubehandlede meldekort på kjeden, så koblingen settes tilbake slik den var.
     */
    private fun TestApplicationContextMedPostgres.knyttKunTilGrunnlaget(
        meldekortbehandlingId: MeldekortId,
        grunnlag: MeldekortId,
    ) {
        (sessionFactory as PostgresSessionFactory).withSession { session ->
            session.run(
                queryOf(
                    """
                    update meldekortbehandling
                    set meldeperioder = (
                        select jsonb_agg(meldeperiode || jsonb_build_object('brukersMeldekortIder', jsonb_build_array(:grunnlag)) order by ordinalitet)
                        from jsonb_array_elements(meldeperioder) with ordinality as t(meldeperiode, ordinalitet)
                    )
                    where id = :id
                    """,
                    mapOf("id" to meldekortbehandlingId.toString(), "grunnlag" to grunnlag.toString()),
                ).asUpdate,
            )
        }
    }

    private fun TestApplicationContext.hentKoblinger(meldekortbehandlingId: MeldekortId): Map<MeldeperiodeKjedeId, List<MeldekortId>> =
        meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandlingId)!!.meldeperioder!!.associate { meldeperiode ->
            meldeperiode.kjedeId to meldeperiode.brukersMeldekort.map { it.id }
        }

    private suspend fun ApplicationTestBuilder.mottaMeldekortFraBruker(
        tac: TestApplicationContext,
        sak: Sak,
        kjedeIndeks: Int,
    ): BrukersMeldekort {
        val meldeperiode = sak.meldeperiodeKjeder[kjedeIndeks].hentSisteMeldeperiode()
        val (_, brukersMeldekort) = mottaMeldekortRequest(
            tac = tac,
            meldeperiodeId = meldeperiode.id,
            sakId = sak.id,
            dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
        )
        return brukersMeldekort!!
    }
}
