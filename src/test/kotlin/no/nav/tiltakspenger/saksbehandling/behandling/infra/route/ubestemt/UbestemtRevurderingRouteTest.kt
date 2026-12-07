package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.ubestemt

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetBody
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.infra.route.rammebehandlingJson
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytRammebehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.konverterRevurdering
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendRevurderingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settRammebehandlingPåVent
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.statistikk.hentSaksstatistikk
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkBehandlingStatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.AutomatiskOpprettetRevurderingGrunn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring
import org.json.JSONObject
import org.junit.jupiter.api.Test

class UbestemtRevurderingRouteTest {

    private fun JSONObject.rammebehandling(id: Any): JSONObject {
        val behandlinger = getJSONArray("rammebehandlinger")
        return (0 until behandlinger.length()).map { behandlinger.getJSONObject(it) }
            .single { it.getString("id") == id.toString() }
    }

    private fun JSONObject.gyldigeKommandoer(): List<String> =
        getJSONArray("gyldigeKommandoer").let { json -> (0 until json.length()).map { json.getString(it) } }

    /** Revurderingen slik den ville blitt lagret om saksbehandler tok og konverterte den til stans i samme handling. */
    private fun Revurdering.tildeltOgKonvertertTilStans(): Revurdering = copy(
        saksbehandler = ObjectMother.saksbehandler().navIdent,
        status = Rammebehandlingsstatus.UNDER_BEHANDLING,
        resultat = Revurderingsresultat.Stans.empty,
    )

    @Test
    fun `systemet oppretter en ubestemt revurdering som er klar til behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)

            val lagret = tac.behandlingContext.rammebehandlingRepo.hent(revurdering.id) as Revurdering
            lagret shouldBe revurdering
            lagret.resultat shouldBe Revurderingsresultat.Ubestemt
            lagret.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
            lagret.saksbehandler.shouldBeNull()
            lagret.automatiskOpprettetGrunn!!.endring shouldBe TiltaksdeltakerEndring.AvbruttDeltakelse

            val behandlingJson = hentSakForSaksnummer(tac, sak.saksnummer)!!.rammebehandling(revurdering.id)
            behandlingJson.getString("resultat") shouldBe "UBESTEMT"
            behandlingJson.getJSONArray("automatiskOpprettedeGrunner").length() shouldBe 1
        }
    }

    @Test
    fun `ubestemt revurdering tilbyr konvertering også før den er tatt`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)

            val kommandoer = hentSakForSaksnummer(tac, sak.saksnummer)!!.rammebehandling(revurdering.id).gyldigeKommandoer()
            kommandoer shouldContain "KonverterRevurdering"
            kommandoer shouldContain "TildelSaksbehandler"
        }
    }

    @Test
    fun `ubestemt revurdering tilbyr konvertering og avbryting når den er tatt, og kan avbrytes`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!

            val kommandoer = hentSakForSaksnummer(tac, sak.saksnummer)!!.rammebehandling(revurdering.id).gyldigeKommandoer()
            kommandoer shouldContain "KonverterRevurdering"
            kommandoer shouldContain "Avbryt"

            val (_, _, avbrutt) = avbrytRammebehandling(
                tac = tac,
                saksnummer = sak.saksnummer,
                sakId = sak.id,
                rammebehandlingId = revurdering.id,
            )!!
            avbrutt!!.status shouldBe Rammebehandlingsstatus.AVBRUTT
        }
    }

    @Test
    fun `ubestemt revurdering konverteres til stans, og beholder grunnen`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!

            val (_, konvertert, sakJson) = konverterRevurdering(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                revurderingType = "STANS",
            )!!

            konvertert.resultat shouldBe Revurderingsresultat.Stans.empty
            konvertert.automatiskOpprettetGrunn shouldBe revurdering.automatiskOpprettetGrunn
            sakJson.rammebehandlingJson(revurdering.id)["resultat"].asString() shouldBe "STANS"
        }
    }

    @Test
    fun `ubestemt revurdering som ikke er tatt, tildeles saksbehandleren som konverterer den`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val saksbehandler = ObjectMother.saksbehandler()

            val (_, konvertert, sakJson) = konverterRevurdering(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                revurderingType = "STANS",
                saksbehandler = saksbehandler,
            )!!

            konvertert.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
            konvertert.saksbehandler shouldBe saksbehandler.navIdent
            konvertert.resultat shouldBe Revurderingsresultat.Stans.empty
            konvertert.automatiskOpprettedeGrunner shouldBe revurdering.automatiskOpprettedeGrunner
            konvertert.saksopplysninger shouldBe revurdering.saksopplysninger
            sakJson.rammebehandlingJson(revurdering.id).let {
                it["resultat"].asString() shouldBe "STANS"
                it["saksbehandler"].asString() shouldBe saksbehandler.navIdent
            }
            tac.sessionFactory.hentSaksstatistikk(sak.id).last().also {
                it.hendelse shouldBe "oppdatert_saksbehandler_beslutter"
                it.behandlingStatus shouldBe StatistikkBehandlingStatus.UNDER_BEHANDLING
                it.saksbehandler shouldBe saksbehandler.navIdent
            }
        }
    }

    @Test
    fun `ubestemt revurdering som er satt på vent, verken tildeles eller konverteres`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!
            settRammebehandlingPåVent(tac, sak.id, revurdering.id)!!

            konverterRevurdering(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                revurderingType = "STANS",
                forventet = ForventetRespons(
                    status = 400,
                    body = ForventetBody.Json("""{"melding": "Behandlingen er satt på vent.", "kode": "behandlingen_kan_ikke_være_satt_på_vent"}"""),
                    contentType = "application/json; charset=UTF-8",
                ),
            ).shouldBeNull()
            (tac.behandlingContext.rammebehandlingRepo.hent(revurdering.id) as Revurdering).let {
                it.resultat shouldBe Revurderingsresultat.Ubestemt
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
                it.saksbehandler.shouldBeNull()
            }
        }
    }

    /**
     * Tildeling og konvertering i samme handling lagres bare hvis revurderingen fortsatt er slik saksbehandler lastet den.
     * Ellers kunne den overskrive en annen saksbehandlers tildeling, en ventestatus, eller saksopplysningene jobben lagret med en ny grunn.
     */
    @Test
    fun `tildeling og konvertering lagres ikke hvis revurderingen er endret siden den ble lastet`() {
        withTestApplicationContextAndPostgres { tac ->
            val repo = tac.behandlingContext.rammebehandlingRepo

            val (tattSak, tatt) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val tattFørTildeling = repo.hent(tatt.id) as Revurdering
            taRammebehandlinger(tac, listOf(tattSak.id to tatt.id), saksbehandler = ObjectMother.saksbehandler(navIdent = "Z999999"))!!
            repo.tildelOgKonverterUbestemtRevurdering(tattFørTildeling.tildeltOgKonvertertTilStans(), null) shouldBe false
            (repo.hent(tatt.id) as Revurdering).let {
                it.saksbehandler shouldBe "Z999999"
                it.resultat shouldBe Revurderingsresultat.Ubestemt
            }

            val (påVentSak, påVent) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val påVentFørTildeling = repo.hent(påVent.id) as Revurdering
            taRammebehandlinger(tac, listOf(påVentSak.id to påVent.id))!!
            settRammebehandlingPåVent(tac, påVentSak.id, påVent.id)!!
            repo.tildelOgKonverterUbestemtRevurdering(påVentFørTildeling.tildeltOgKonvertertTilStans(), null) shouldBe false
            (repo.hent(påVent.id) as Revurdering).let {
                it.saksbehandler.shouldBeNull()
                it.ventestatus.erSattPåVent shouldBe true
                it.resultat shouldBe Revurderingsresultat.Ubestemt
            }

            val (_, nyGrunn) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val nyGrunnFørTildeling = repo.hent(nyGrunn.id) as Revurdering
            val medNyGrunn = nyGrunnFørTildeling.leggTilAutomatiskOpprettetGrunn(
                AutomatiskOpprettetRevurderingGrunn(
                    endring = TiltaksdeltakerEndring.IkkeAktuellDeltakelse,
                    tiltaksdeltakerId = nyGrunn.automatiskOpprettetGrunn!!.tiltaksdeltakerId,
                    lagtTil = nå(tac.clock),
                ),
                oppdaterteSaksopplysninger = nyGrunnFørTildeling.saksopplysninger.copy(oppslagstidspunkt = nå(tac.clock)),
            )
            repo.lagreAutomatiskOpprettedeGrunner(medNyGrunn, null) shouldBe true
            repo.tildelOgKonverterUbestemtRevurdering(nyGrunnFørTildeling.tildeltOgKonvertertTilStans(), null) shouldBe false
            repo.hent(nyGrunn.id) shouldBe medNyGrunn
        }
    }

    /**
     * Jobben for oppdatert tiltaksdeltakelse legger til grunner mens saksbehandler kan ha revurderingen åpen.
     * Saksbehandlers lagring skal derfor ikke overskrive dem, og en revurdering som ikke lenger er ubestemt skal ikke få nye.
     */
    @Test
    fun `grunn lagt til mens revurderingen er åpen beholdes ved lagring og konvertering, og varsles til den er lagret`() {
        withTestApplicationContextAndPostgres { tac ->
            val repo = tac.behandlingContext.rammebehandlingRepo
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!
            val tatt = repo.hent(revurdering.id) as Revurdering
            val medNyGrunn = tatt.leggTilAutomatiskOpprettetGrunn(
                AutomatiskOpprettetRevurderingGrunn(
                    endring = TiltaksdeltakerEndring.IkkeAktuellDeltakelse,
                    tiltaksdeltakerId = revurdering.automatiskOpprettetGrunn!!.tiltaksdeltakerId,
                    lagtTil = nå(tac.clock),
                ),
                oppdaterteSaksopplysninger = null,
            )

            repo.lagreAutomatiskOpprettedeGrunner(medNyGrunn, null) shouldBe true
            // Saksbehandlers lagring tar utgangspunkt i revurderingen fra før grunnen ble lagt til.
            repo.lagre(tatt)
            (repo.hent(revurdering.id) as Revurdering).automatiskOpprettedeGrunner shouldBe medNyGrunn.automatiskOpprettedeGrunner
            hentSakForSaksnummer(tac, sak.saksnummer)!!.rammebehandling(revurdering.id).getJSONArray("automatiskOpprettedeGrunner").let {
                it.length() shouldBe 2
                it.getJSONObject(0).getBoolean("lagtTilEtterSistEndret") shouldBe false
                it.getJSONObject(1).getBoolean("lagtTilEtterSistEndret") shouldBe true
            }

            val (_, konvertert) = konverterRevurdering(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                revurderingType = "STANS",
            )!!

            konvertert.automatiskOpprettedeGrunner shouldBe medNyGrunn.automatiskOpprettedeGrunner
            hentSakForSaksnummer(tac, sak.saksnummer)!!.rammebehandling(revurdering.id).getJSONArray("automatiskOpprettedeGrunner")
                .getJSONObject(1).getBoolean("lagtTilEtterSistEndret") shouldBe false
            repo.lagreAutomatiskOpprettedeGrunner(medNyGrunn, null) shouldBe false
            (repo.hent(revurdering.id) as Revurdering).automatiskOpprettedeGrunner shouldBe medNyGrunn.automatiskOpprettedeGrunner
        }
    }

    /**
     * Jobben laster revurderingen før den henter saksopplysningene på nytt, og en saksbehandler kan ta den i mellomtiden.
     * Lagringen avvises da, slik at saksopplysningene saksbehandler jobber med ikke byttes ut.
     * Jobben prøver igjen ved neste kjøring og legger da bare til grunnen.
     */
    @Test
    fun `grunn med oppdaterte saksopplysninger lagres ikke hvis revurderingen er tatt etter at den ble lastet`() {
        withTestApplicationContextAndPostgres { tac ->
            val repo = tac.behandlingContext.rammebehandlingRepo
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            val ikkeTatt = repo.hent(revurdering.id) as Revurdering
            ikkeTatt.saksbehandler shouldBe null
            val medNyGrunn = ikkeTatt.leggTilAutomatiskOpprettetGrunn(
                AutomatiskOpprettetRevurderingGrunn(
                    endring = TiltaksdeltakerEndring.IkkeAktuellDeltakelse,
                    tiltaksdeltakerId = revurdering.automatiskOpprettetGrunn!!.tiltaksdeltakerId,
                    lagtTil = nå(tac.clock),
                ),
                oppdaterteSaksopplysninger = ikkeTatt.saksopplysninger.copy(oppslagstidspunkt = nå(tac.clock)),
            )
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!

            repo.lagreAutomatiskOpprettedeGrunner(medNyGrunn, null) shouldBe false
            (repo.hent(revurdering.id) as Revurdering).let {
                it.automatiskOpprettedeGrunner shouldBe ikkeTatt.automatiskOpprettedeGrunner
                it.saksopplysninger shouldBe ikkeTatt.saksopplysninger
            }
        }
    }

    /**
     * Saksbehandler kan ha lastet revurderingen før jobben la til en ny grunn.
     * Konvertering og avbryting avvises da, slik at endringen ikke blir stående som håndtert uten at noen har sett den.
     */
    @Test
    fun `konvertering og avbryting avvises når det er lagt til grunner saksbehandler ikke har fått vist`() {
        withTestApplicationContextAndPostgres { tac ->
            val repo = tac.behandlingContext.rammebehandlingRepo
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!
            val medNyGrunn = (repo.hent(revurdering.id) as Revurdering).leggTilAutomatiskOpprettetGrunn(
                AutomatiskOpprettetRevurderingGrunn(
                    endring = TiltaksdeltakerEndring.IkkeAktuellDeltakelse,
                    tiltaksdeltakerId = revurdering.automatiskOpprettetGrunn!!.tiltaksdeltakerId,
                    lagtTil = nå(tac.clock),
                ),
                oppdaterteSaksopplysninger = null,
            )
            repo.lagreAutomatiskOpprettedeGrunner(medNyGrunn, null) shouldBe true
            val forventetFeil = ForventetRespons(
                status = 409,
                body = ForventetBody.Json(
                    """
                    {
                      "melding": "Tiltaksdeltakelsen er endret igjen siden du åpnet behandlingen. Last inn behandlingen på nytt og se gjennom de nye endringene.",
                      "kode": "har_nye_automatisk_opprettede_grunner"
                    }
                    """.trimIndent(),
                ),
                contentType = "application/json; charset=UTF-8",
            )

            konverterRevurdering(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                revurderingType = "STANS",
                antallVisteAutomatiskOpprettedeGrunner = 1,
                forventet = forventetFeil,
            ).shouldBeNull()
            avbrytRammebehandling(
                tac = tac,
                saksnummer = sak.saksnummer,
                sakId = sak.id,
                rammebehandlingId = revurdering.id,
                antallVisteAutomatiskOpprettedeGrunner = 1,
                forventet = forventetFeil,
            ).shouldBeNull()
            repo.hent(revurdering.id) shouldBe medNyGrunn

            val (_, _, avbrutt) = avbrytRammebehandling(
                tac = tac,
                saksnummer = sak.saksnummer,
                sakId = sak.id,
                rammebehandlingId = revurdering.id,
                antallVisteAutomatiskOpprettedeGrunner = 2,
            )!!
            avbrutt!!.status shouldBe Rammebehandlingsstatus.AVBRUTT
        }
    }

    @Test
    fun `konvertering og avbryting avvises når antallet viste grunner mangler`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!
            val saksbehandler = ObjectMother.saksbehandler()
            val jwt = tac.lagToken()
            tac.leggTilBruker(jwt, saksbehandler)
            val forventet = ForventetRespons(status = 400, contentType = "application/json; charset=UTF-8")

            defaultRequestWithAssertions(
                HttpMethod.POST,
                "/sak/${sak.id}/behandling/${revurdering.id}/konverter",
                jwt = jwt,
                forventet = forventet,
                body = """{"revurderingType": "STANS"}""",
            )
            defaultRequestWithAssertions(
                HttpMethod.POST,
                "/sak/${sak.saksnummer}/avbryt-aktiv-behandling",
                jwt = jwt,
                forventet = forventet,
                body = """{"behandlingId": "${revurdering.id}", "begrunnelse": "begrunnelse"}""",
            )
            val lagret = tac.behandlingContext.rammebehandlingRepo.hent(revurdering.id) as Revurdering
            lagret.resultat shouldBe Revurderingsresultat.Ubestemt
            lagret.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
        }
    }

    @Test
    fun `ubestemt revurdering kan verken oppdateres eller sendes til beslutning`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)
            taRammebehandlinger(tac, listOf(sak.id to revurdering.id))!!

            oppdaterRevurderingStans(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
            ).also { (_, _, response) -> response harKode "feil_resultattype" }

            sendRevurderingTilBeslutningForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = revurdering.id,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
            )

            val lagret = tac.behandlingContext.rammebehandlingRepo.hent(revurdering.id)
            lagret.resultat shouldBe Revurderingsresultat.Ubestemt
            lagret.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
        }
    }

    @Test
    fun `ubestemt revurdering må ha en automatisk opprettet grunn`() {
        withTestApplicationContextAndPostgres { tac ->
            val (_, revurdering) = iverksettSøknadsbehandlingOgOpprettUbestemtRevurdering(tac)

            shouldThrow<IllegalArgumentException> {
                revurdering.copy(automatiskOpprettedeGrunner = null)
            }.message shouldBe "En ubestemt revurdering må ha en automatisk opprettet grunn"
        }
    }
}
