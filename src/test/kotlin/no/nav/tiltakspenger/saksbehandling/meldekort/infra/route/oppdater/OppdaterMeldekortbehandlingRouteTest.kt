package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.oppdater

import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetBody
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldeperiodebehandlingType
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.dto.MeldekortDagStatusDTO
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.httpKlientUventetStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilOppdatertMeldeperiodeDTO
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.defaultMeldeperioderBasertPåMeldekort
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgBesluttertarMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import org.json.JSONObject
import org.junit.jupiter.api.Test

class OppdaterMeldekortbehandlingRouteTest {

    @Test
    fun `kan oppdatere meldekortbehandling`() {
        // Kjøres mot postgres for å dekke skrive- og lesesiden av begrunnelsen i databaselaget.
        withTestApplicationContextAndPostgres { tac ->
            val (_, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                begrunnelse = "oppdatert begrunnelse",
            )!!

            meldekortbehandling.begrunnelse!!.verdi shouldBe "oppdatert begrunnelse"
            tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!.begrunnelse!!.verdi shouldBe "oppdatert begrunnelse"
        }
    }

    /**
     * Prioriteringen er et felt i behandlingsskjemaet, så den settes og fjernes ved å lagre skjemaet.
     * Kjøres mot postgres for å dekke skrive- og lesesiden av prioriteringen i databaselaget.
     */
    @Test
    fun `kan prioritere meldekortbehandlingen og fjerne prioriteringen igjen`() {
        withTestApplicationContextAndPostgres { tac ->
            var prioritertJson: String? = null
            val (sak, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                prioriteringBegrunnelse = "Bruker står uten inntekt",
                medJsonBody = { prioritertJson = it },
            )!!

            JSONObject(prioritertJson).getJSONObject("meldekortbehandlinger")
                .getJSONObject(meldekortbehandling.id.toString())
                .getJSONObject("prioritering")
                .getJSONObject("begrunnelse").apply {
                    getString("verdi") shouldBe "Bruker står uten inntekt"
                    getBoolean("erSladdet") shouldBe false
                }
            meldekortbehandling.prioritering shouldBe Prioritering.create("Bruker står uten inntekt")
            tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!.prioritering shouldBe Prioritering.create("Bruker står uten inntekt")

            val (_, ikkePrioritert, _) = oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                medJsonBody = {
                    JSONObject(it).getJSONObject("meldekortbehandlinger")
                        .getJSONObject(meldekortbehandling.id.toString())
                        .isNull("prioritering") shouldBe true
                },
            )!!

            ikkePrioritert.prioritering.shouldBeNull()
            tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!.prioritering.shouldBeNull()
        }
    }

    /**
     * En prioritering uten begrunnelse gir ingen mening, så klienten må sende null for å fjerne den.
     */
    @Test
    fun `prioritering med blank begrunnelse avvises`() {
        withTestApplicationContext { tac ->
            this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                prioriteringBegrunnelse = "  ",
                forventet = ForventetRespons(
                    status = 400,
                    contentType = "application/json; charset=UTF-8",
                    body = ForventetBody.Json(
                        """{"melding":"Kunne ikke deserialisere request","kode":"ugyldig_request"}""",
                    ),
                ),
            ).shouldBeNull()
        }
    }

    /**
     * Klienten sender sistEndret slik den fikk den i responsen, så en oppdatering på et utdatert bilde av behandlingen avvises.
     * Kjøres mot postgres for å kontrollere at sistEndret er uendret etter rundturen gjennom databasen og json.
     */
    @Test
    fun `oppdatering avvises når behandlingen er endret siden klienten hentet den`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _, behandling) = this.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac)!!
            val opprinneligSistEndret = behandling.sistEndret.toString()

            var sistEndretFraResponsen: String? = null
            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                sistEndret = opprinneligSistEndret,
                medJsonBody = {
                    sistEndretFraResponsen = JSONObject(it)
                        .getJSONObject("meldekortbehandlinger")
                        .getJSONObject(behandling.id.toString())
                        .getString("sistEndret")
                },
            ).shouldNotBeNull()

            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                sistEndret = sistEndretFraResponsen!!,
            ).shouldNotBeNull()

            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                sistEndret = opprinneligSistEndret,
                forventet = ForventetRespons(
                    status = 409,
                    contentType = "application/json; charset=UTF-8",
                    body = ForventetBody.Json(
                        """{"melding":"Meldekortbehandlingen er endret siden du hentet den. Last saken på nytt og prøv igjen.","kode":"behandlingen_er_endret_samtidig"}""",
                    ),
                ),
            ).shouldBeNull()
        }
    }

    @Test
    fun `meldekortperioden kan ikke være frem i tid`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                vedtaksperiode = 1.januar(2030) til 31.januar(2030),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = {
                    it harKode "meldekortperioden_kan_ikke_være_frem_i_tid"
                },
            )
        }
    }

    /**
     * Sjekken gjelder meldeperiodene som sendes inn, ikke de som er lagret på behandlingen fra før.
     */
    @Test
    fun `meldeperioder frem i tid kan fjernes, men ikke legges til igjen`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sak, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(
                tac = tac,
                vedtaksperiode = 1.januar(2030) til 31.januar(2030),
            )!!
            val meldeperioderFremITid = defaultMeldeperioderBasertPåMeldekort(tac, sak.id, meldekortbehandling.id)

            val (_, tom, _) = oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                meldeperioder = emptyList(),
            )!!
            tom.meldeperioder shouldBe null

            oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                meldeperioder = meldeperioderFremITid,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = {
                    it harKode "meldekortperioden_kan_ikke_være_frem_i_tid"
                },
            ).shouldBeNull()
        }
    }

    @Test
    fun `simuleringsfeil stopper ikke oppdateringen - behandlingen lagres uten simulering`() {
        withTestApplicationContextAndPostgres { tac ->
            tac.utbetalingFakeKlient.simulerFeil = KunneIkkeSimulere.UkjentFeil(
                httpKlientUventetStatus(statusCode = 500, body = "simulering feilet"),
            )

            val (_, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
            )!!

            val lagret = tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!
            lagret.simulering.shouldBeNull()
            lagret.beregning.shouldNotBeNull()
        }
    }

    @Test
    fun `kan velge å ikke journalføre vedtaksbrev`() {
        withTestApplicationContextAndPostgres { tac ->
            val (_, _, _, meldekortbehandling, json) = this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                skalJournalføreVedtaksbrev = false,
            )!!

            meldekortbehandling.skalJournalføreVedtaksbrev shouldBe false
            meldekortbehandling.skalDistribuereVedtaksbrev shouldBe false
            tac.meldekortContext.meldekortbehandlingRepo.hent(meldekortbehandling.id)!!.skalJournalføreVedtaksbrev shouldBe false
            val behandlingJson = json.getJSONObject("meldekortbehandlinger").getJSONObject(meldekortbehandling.id.toString())
            behandlingJson.getBoolean("skalJournalføreVedtaksbrev") shouldBe false
            behandlingJson.getBoolean("skalDistribuereVedtaksbrev") shouldBe false
        }
    }

    @Test
    fun `kan velge å distribuere vedtaksbrev når behandlingen ikke har korrigering`() {
        withTestApplicationContext { tac ->
            val (_, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                skalDistribuereVedtaksbrev = true,
            )!!

            meldekortbehandling.harKorrigering shouldBe false
            meldekortbehandling.skalJournalføreVedtaksbrev shouldBe true
            meldekortbehandling.skalDistribuereVedtaksbrev shouldBe true
        }
    }

    @Test
    fun `kan ikke distribuere vedtaksbrev uten å journalføre det`() {
        withTestApplicationContext { tac ->
            val (sak) = this.iverksettSøknadsbehandling(tac = tac)
            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjedeId)!!

            opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
                skalJournalføreVedtaksbrev = false,
                skalDistribuereVedtaksbrev = true,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = {
                    it harKode "kan_ikke_distribuere_vedtaksbrev_uten_journalføring"
                },
            ).shouldBeNull()
        }
    }

    @Test
    fun `kan velge å distribuere vedtaksbrev ved korrigering`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = this.iverksettSøknadsbehandling(tac = tac)
            val kjedeId = sak.meldeperiodeKjeder.first().kjedeId
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjedeId)!!

            val (_, korrigering, json) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
                skalDistribuereVedtaksbrev = true,
            )!!

            korrigering.harKorrigering shouldBe true
            korrigering.skalDistribuereVedtaksbrev shouldBe true
            tac.meldekortContext.meldekortbehandlingRepo.hent(korrigering.id)!!.skalDistribuereVedtaksbrev shouldBe true
            json.getJSONObject("meldekortbehandlinger")
                .getJSONObject(korrigering.id.toString())
                .getBoolean("skalDistribuereVedtaksbrev") shouldBe true
        }
    }

    @Test
    fun `kan oppdatere meldekortbehandling som spenner over to meldeperioder`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            // Starter på en onsdag
            val vedtaksperiode = 1.april(2026) til 30.april(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )

            val toMeldeperioder = sak.meldeperiodeKjeder.take(2).map {
                it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
            }

            val (oppdatertSak, oppdatertMeldekortbehandling) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                meldeperioder = toMeldeperioder,
            )!!

            oppdatertMeldekortbehandling.meldeperioder!!.meldeperioder.size shouldBe 2
            oppdatertMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
            oppdatertMeldekortbehandling.beløpTotal!! shouldBeGreaterThan 0
            oppdatertMeldekortbehandling.periode shouldBe (30.mars(2026) til 26.april(2026))

            oppdatertSak.meldekortbehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `kan oppdatere meldekortbehandling som spenner over tre meldeperioder`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            // 30.mars(2026) er en mandag, 10.mai(2026) er en søndag => 3 meldeperioder (14 + 14 + 14 dager)
            val vedtaksperiode = 1.april(2026) til 10.mai(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )
            sak.meldeperiodeKjeder.size shouldBe 3

            val treMeldeperioder = sak.meldeperiodeKjeder.take(3).map {
                it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
            }

            val (oppdatertSak, oppdatertMeldekortbehandling) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                meldeperioder = treMeldeperioder,
            )!!

            oppdatertMeldekortbehandling.meldeperioder!!.meldeperioder.size shouldBe 3
            oppdatertMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
            oppdatertMeldekortbehandling.beløpTotal!! shouldBeGreaterThan 0
            oppdatertMeldekortbehandling.periode shouldBe (30.mars(2026) til 10.mai(2026))

            oppdatertSak.meldekortbehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `kan oppdatere meldekortbehandling med ikke-sammenhengende meldeperioder`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val vedtaksperiode = 1.april(2026) til 10.mai(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )
            sak.meldeperiodeKjeder.size shouldBe 3

            // Hopper over meldeperiode 2 (midten).
            // Kjede 0 og kjede 2 er ikke sammenhengende.
            // Det er nå støttet å ha hull mellom meldeperiodene i en behandling.
            val ikkeSammenhengendeMeldeperioder = listOf(
                sak.meldeperiodeKjeder[0].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
                sak.meldeperiodeKjeder[2].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
            )

            val (oppdatertSak, oppdatertMeldekortbehandling) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                meldeperioder = ikkeSammenhengendeMeldeperioder,
            )!!

            oppdatertMeldekortbehandling.meldeperioder!!.meldeperioder.size shouldBe 2
            oppdatertMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
            // Totalperioden spenner over hele intervallet, inkludert hullet i midten.
            oppdatertMeldekortbehandling.periode shouldBe (30.mars(2026) til 10.mai(2026))

            oppdatertSak.meldekortbehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `beregner korrekt for ikke-sammenhengende meldeperioder`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val vedtaksperiode = 1.april(2026) til 10.mai(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )
            sak.meldeperiodeKjeder.size shouldBe 3

            val kjede0 = sak.meldeperiodeKjeder[0].kjedeId
            val kjede1 = sak.meldeperiodeKjeder[1].kjedeId
            val kjede2 = sak.meldeperiodeKjeder[2].kjedeId

            // Behandler periode 1 og 3, hopper over periode 2 (hull i midten)
            val ikkeSammenhengendeMeldeperioder = listOf(
                sak.meldeperiodeKjeder[0].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
                sak.meldeperiodeKjeder[2].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
            )

            val (_, oppdatertMeldekortbehandling) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjede0,
                meldeperioder = ikkeSammenhengendeMeldeperioder,
            )!!

            val beregning = oppdatertMeldekortbehandling.beregning!!

            // Beregningen omfatter kun de to behandlede kjedene - ingen beregning for hullet (periode 2)
            beregning.beregninger.map { it.kjedeId }.toSet() shouldBe setOf(kjede0, kjede2)
            beregning.beregninger.none { it.kjedeId == kjede1 } shouldBe true

            val beløpKjede0 = beregning.beregninger.single { it.kjedeId == kjede0 }.totalBeløp
            val beløpKjede2 = beregning.beregninger.single { it.kjedeId == kjede2 }.totalBeløp

            beløpKjede0 shouldBeGreaterThan 0
            beløpKjede2 shouldBeGreaterThan 0
            oppdatertMeldekortbehandling.beløpTotal shouldBe (beløpKjede0 + beløpKjede2)
        }
    }

    @Test
    fun `beregning beholder urørt midtre meldeperiode mellom to behandlede - ingen hull`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val vedtaksperiode = 1.april(2026) til 10.mai(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )
            sak.meldeperiodeKjeder.size shouldBe 3

            val kjede0 = sak.meldeperiodeKjeder[0].kjedeId
            val kjede1 = sak.meldeperiodeKjeder[1].kjedeId
            val kjede2 = sak.meldeperiodeKjeder[2].kjedeId

            // Iverksett alle tre meldeperiodene, slik at kjede 1 (midten) har en gjeldende beregning
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjede0)!!
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjede1)!!
            opprettOgIverksettMeldekortbehandling(tac = tac, sakId = sak.id, kjedeId = kjede2)!!

            // Korriger periode 1 og 3 (ikke-sammenhengende).
            // Midterste periode er uendret.
            val (_, korrigering) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjede0,
                meldeperioder = listOf(
                    sak.meldeperiodeKjeder[0].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
                    sak.meldeperiodeKjeder[2].hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO(),
                ),
            )!!

            // Behandlingen eier kun kjede 0 og 2
            korrigering.meldeperioder!!.meldeperioder.size shouldBe 2

            // Men beregningen inkluderer også den uendrede kjede 1 i midten, for å unngå hull
            korrigering.beregning!!.beregninger.map { it.kjedeId } shouldBe listOf(kjede0, kjede1, kjede2)
        }
    }

    @Test
    fun `kan ikke oppdatere meldekortbehandling med samme meldeperiodekjede flere ganger`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val vedtaksperiode = 1.april(2026) til 30.april(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )

            val sammeKjede = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()

            opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                meldeperioder = listOf(sammeKjede, sammeKjede),
                forventet = ForventetRespons(500, contentType = "application/json; charset=UTF-8"),
            )
        }
    }

    @Test
    fun `kan ikke oppdatere meldekortbehandling med flere utfylte dager enn meldeperioden tillater`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2026) til 30.april(2026)),
            )
            val kjede = sak.meldeperiodeKjeder[1]
            val meldeperiode = kjede.hentSisteMeldeperiode()
            val alleDagerDeltatt = meldeperiode.tilOppdatertMeldeperiodeDTO(
                meldeperiode.periode.datoer.map { MeldekortDagStatusDTO.DELTATT_UTEN_LØNN_I_TILTAKET }.toList(),
            )

            opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjede.kjedeId,
                meldeperioder = listOf(alleDagerDeltatt),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = {
                    it harKode "for_mange_dager_utfylt"
                },
            )
        }
    }

    @Test
    fun `kan ikke oppdatere meldekortbehandling med utdatert versjon av meldeperiode`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            // Søknadsbehandling dekker tirsdag 31.mars - søndag 12.april (1.april er onsdag)
            // Revurderingen forlenger bakover til mandag 30.mars, slik at 30.mars og 31.mars går fra "ingen rett" til "har rett" og kjeden får en ny versjon.
            // Én deltakelse som dekker begge periodene, slik at revurderingen gjelder samme deltakelse som innvilgelsen.
            val tiltaksdeltakelse = tiltaksdeltakelse(30.mars(2026) til 12.april(2026))
            val (sak) = this.iverksettSøknadsbehandlingOgRevurderingInnvilgelse(
                tac = tac,
                søknadsbehandlingInnvilgelsesperioder = innvilgelsesperioder(periode = 1.april(2026) til 12.april(2026), valgtTiltaksdeltakelse = tiltaksdeltakelse),
                revurderingInnvilgelsesperioder = innvilgelsesperioder(periode = 30.mars(2026) til 12.april(2026), valgtTiltaksdeltakelse = tiltaksdeltakelse),
            )

            val kjede = sak.meldeperiodeKjeder.first()
            kjede.size shouldBe 2 // versjon 1 (søknadsbehandling) og versjon 2 (revurdering)

            // Bruker den utdaterte (første) versjonen av meldeperioden.
            // Den har et annet girRett-mønster enn siste versjon, så valideringen i UtfyltMeldeperiode skal feile.
            val utdatertMeldeperiode = kjede.first().tilOppdatertMeldeperiodeDTO()

            opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjede.kjedeId,
                meldeperioder = listOf(utdatertMeldeperiode),
                forventet = ForventetRespons(500, contentType = "application/json; charset=UTF-8"),
            )
        }
    }

    @Test
    fun `kan ikke oppdatere meldekortbehandling med kjedeId som ikke finnes på saken`() {
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContext(clock = clock) { tac ->
            val vedtaksperiode = 1.april(2026) til 30.april(2026)
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode),
            )

            // Bygger en gyldig DTO basert på sakens første meldeperiode, men setter en kjedeId som ikke finnes på saken.
            val gyldigDto = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
            val ukjentKjede = gyldigDto.copy(kjedeId = "2099-01-05/2099-01-18")

            opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                meldeperioder = listOf(ukjentKjede),
                forventet = ForventetRespons(500, contentType = "application/json; charset=UTF-8"),
            )
        }
    }

    @Test
    fun `kan legge til en kjede som en nyere behandling har iverksatt mens denne var åpen`() {
        // Kjøres mot postgres for å verifisere at saken kan hentes fra databasen igjen etter hvert steg.
        val clock = TikkendeKlokke(fixedClockAt(12.mai(2026)))

        withTestApplicationContextAndPostgres(clock = clock) { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1.april(2026) til 30.april(2026)),
            )
            val førsteKjede = sak.meldeperiodeKjeder[0].kjedeId
            val andreKjede = sak.meldeperiodeKjeder[1].kjedeId

            // Den eldste behandlingen er åpen mens en nyere behandling av andre kjede opprettes og iverksettes.
            val (_, eldsteBehandling) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = førsteKjede,
            )!!
            val (_, _, nyesteBehandling) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = andreKjede,
            )!!

            // Saksbehandler utvider den eldste behandlingen med andre kjede, som da blir en korrigering.
            val (_, oppdatertEldsteBehandling) = oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = eldsteBehandling.id,
                meldeperioder = sak.meldeperiodeKjeder.take(2).map {
                    it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
                },
            )!!

            oppdatertEldsteBehandling.meldeperioder!!.meldeperioder.map { it.kjedeId to it.type } shouldBe listOf(
                førsteKjede to MeldeperiodebehandlingType.FØRSTE_BEHANDLING,
                andreKjede to MeldeperiodebehandlingType.KORRIGERING,
            )

            sendMeldekortbehandlingTilBeslutning(
                tac = tac,
                sakId = sak.id,
                meldekortId = eldsteBehandling.id,
            )!!
            taMeldekortbehanding(
                tac = tac,
                sakId = sak.id,
                meldekortId = eldsteBehandling.id,
                saksbehandlerEllerBeslutter = ObjectMother.beslutter("beslutter"),
            )!!
            val (oppdatertSak) = iverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = eldsteBehandling.id,
            )!!

            // Rekkefølgen per kjede følger iverksettelsen, ikke når behandlingene ble opprettet.
            oppdatertSak.meldekortbehandlinger.hentBehandledeMeldekortForKjede(andreKjede).map { it.id } shouldBe listOf(
                nyesteBehandling.id,
                eldsteBehandling.id,
            )
            oppdatertSak.meldekortbehandlinger.sisteGodkjenteMeldekort!!.id shouldBe eldsteBehandling.id
        }
    }

    @Test
    fun `knytter ubehandlede meldekort fra bruker til meldeperiodene når behandlingen opprettes og lagres`() {
        // Kjøres mot postgres for å verifisere at koblingene lagres og leses fra databasen.
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val førsteKjede = sak.meldeperiodeKjeder[0].kjedeId
            val andreKjede = sak.meldeperiodeKjeder[1].kjedeId
            val førsteMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val andreMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 1)

            val (_, opprettetBehandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = listOf(førsteKjede, andreKjede),
            )!!

            opprettetBehandling.brukersMeldekortIderPerKjede() shouldBe mapOf(
                førsteKjede to listOf(førsteMeldekort.id),
                andreKjede to listOf(andreMeldekort.id),
            )

            // Meldekort mottatt mens behandlingen er åpen knyttes til den når den lagres.
            val korrigertMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            val (_, oppdatertBehandling, _) = oppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = opprettetBehandling.id,
                meldeperioder = sak.meldeperiodeKjeder.take(2).map {
                    it.hentSisteMeldeperiode().tilOppdatertMeldeperiodeDTO()
                },
            )!!

            val forventet = mapOf(
                førsteKjede to listOf(førsteMeldekort.id, korrigertMeldekort.id),
                andreKjede to listOf(andreMeldekort.id),
            )
            oppdatertBehandling.brukersMeldekortIderPerKjede() shouldBe forventet
            tac.meldekortContext.meldekortbehandlingRepo.hent(opprettetBehandling.id)!!.brukersMeldekortIderPerKjede() shouldBe forventet
            hentSakForSaksnummer(tac, sak.saksnummer)!!
                .getJSONObject("meldekortbehandlinger")
                .getJSONObject(opprettetBehandling.id.toString())
                .getJSONArray("meldeperioder")
                .getJSONObject(0)
                .getJSONArray("brukersMeldekortIder")
                .let { ider -> List(ider.length()) { ider.getString(it) } } shouldBe
                listOf(førsteMeldekort.id.toString(), korrigertMeldekort.id.toString())
        }
    }

    @Test
    fun `knytter ikke meldekort som er behandlet av en tidligere behandling, heller ikke når den ble avbrutt`() {
        withTestApplicationContext { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val behandletMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            val (_, _, førsteBehandling) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            førsteBehandling.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(behandletMeldekort.id))

            val korrigering = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            val (_, avbruttBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            avbruttBehandling.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(korrigering.id))
            val (_, avbrutt, _) = avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = avbruttBehandling.id,
            )!!
            avbrutt.meldeperioder!!.brukersMeldekort.map { it.id to it.behandlingId } shouldBe listOf(korrigering.id to avbruttBehandling.id)

            val mottattEtterAvbrytelse = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, nyBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            nyBehandling.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(mottattEtterAvbrytelse.id))
            tac.meldekortContext.meldekortbehandlingRepo.hent(avbruttBehandling.id)!!
                .brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(korrigering.id))
        }
    }

    @Test
    fun `markerer meldekortene som behandlet når behandlingen iverksettes eller avbrytes, men ikke meldekort mottatt etter at den sist ble lagret`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(
                tac = tac,
                innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
            )
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val behandletMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, behandlingUnderBeslutning) = opprettOgBesluttertarMeldekortbehanding(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            val mottattEtterLagring = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)

            val (_, _, iverksatt) = iverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandlingUnderBeslutning.id,
            )!!

            iverksatt.meldeperioder.brukersMeldekort.map { it.id to it.behandlingId } shouldBe listOf(behandletMeldekort.id to iverksatt.id)
            tac.behandlingId(mottattEtterLagring.id) shouldBe null

            val (_, avbruttBehandling, _) = opprettOgOppdaterMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            avbruttBehandling.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(mottattEtterLagring.id))
            val mottattEtterAvbruttLagring = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            avbrytMeldekortbehandling(tac = tac, sakId = sak.id, meldekortId = avbruttBehandling.id)!!
            tac.behandlingId(mottattEtterLagring.id) shouldBe avbruttBehandling.id
            tac.behandlingId(mottattEtterAvbruttLagring.id) shouldBe null

            val (_, _, korrigering) = opprettOgIverksettMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            korrigering.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(mottattEtterAvbruttLagring.id))
            tac.behandlingId(mottattEtterAvbruttLagring.id) shouldBe korrigering.id
            tac.behandlingId(mottattEtterLagring.id) shouldBe avbruttBehandling.id
            tac.behandlingId(behandletMeldekort.id) shouldBe iverksatt.id

            val ubehandlet = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            hentSakForSaksnummer(tac, sak.saksnummer)!!
                .getJSONArray("meldeperiodeKjeder")
                .getJSONObject(0)
                .getJSONArray("brukersMeldekort")
                .let { meldekort ->
                    List(meldekort.length()) { meldekort.getJSONObject(it) }
                        .associate { it.getString("id") to if (it.isNull("behandlingId")) null else it.getString("behandlingId") }
                } shouldBe mapOf(
                behandletMeldekort.id.toString() to iverksatt.id.toString(),
                mottattEtterLagring.id.toString() to avbruttBehandling.id.toString(),
                mottattEtterAvbruttLagring.id.toString() to korrigering.id.toString(),
                ubehandlet.id.toString() to null,
            )
        }
    }

    @Test
    fun `markerer meldekortene som behandlet når en stans som fjerner all rett avbryter behandlingen`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _) = this.iverksettSøknadsbehandling(tac = tac)
            val kjedeId = sak.meldeperiodeKjeder[0].kjedeId
            val brukersMeldekort = mottaMeldekortFraBruker(tac, sak, kjedeIndeks = 0)
            val (_, behandling, _) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeId = kjedeId,
            )!!
            behandling.brukersMeldekortIderPerKjede() shouldBe mapOf(kjedeId to listOf(brukersMeldekort.id))

            iverksettRevurderingStans(tac = tac, sakId = sak.id)

            tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id)!!.erAvbrutt shouldBe true
            tac.behandlingId(brukersMeldekort.id) shouldBe behandling.id
        }
    }

    private fun TestApplicationContext.behandlingId(meldekortId: MeldekortId): MeldekortId? =
        meldekortContext.brukersMeldekortRepo.hentForMeldekortId(meldekortId)!!.behandlingId

    private fun Meldekortbehandling.brukersMeldekortIderPerKjede(): Map<MeldeperiodeKjedeId, List<MeldekortId>> =
        meldeperioder!!.associate { meldeperiode -> meldeperiode.kjedeId to meldeperiode.brukersMeldekort.map { it.id } }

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
