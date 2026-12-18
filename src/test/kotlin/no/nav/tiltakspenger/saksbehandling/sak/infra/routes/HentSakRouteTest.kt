package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.AvvistMetadata
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsvurderingAvvistÅrsak
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.søkFnrSaksnummerOgSakIdRoute
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class HentSakRouteTest {

    /**
     * Veileder er en leserolle med personinnsyn og skal kunne søke opp en sak på fnr, sakId eller saksnummer.
     */
    @Test
    fun `veileder kan søke opp sak på fnr`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            søkFnrSaksnummerOgSakIdRoute(
                tac = tac,
                id = sak.fnr.verdi,
                saksbehandler = ObjectMother.veileder(),
                forventet = ForventetRespons.json(200, """{"saksnummer":"${sak.saksnummer.verdi}","treffPåHistoriskFnr":false}"""),
            ).shouldNotBeNull()
        }
    }

    @Test
    fun `søk på et historisk fnr gir saken på personens gjeldende fnr`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            val historiskFnr = Fnr.random()
            tac.leggTilHistoriskFnr(historisk = historiskFnr, gjeldende = sak.fnr)

            søkFnrSaksnummerOgSakIdRoute(
                tac = tac,
                id = historiskFnr.verdi,
                forventet = ForventetRespons.json(200, """{"saksnummer":"${sak.saksnummer.verdi}","treffPåHistoriskFnr":true}"""),
            ).shouldNotBeNull()
        }
    }

    @Test
    fun `søk uten treff gir egen feil for hver søketype`() {
        withTestApplicationContext { tac ->
            listOf(
                Fnr.random().verdi to """{"melding":"Fant ingen sak for fødselsnummeret","kode":"fant_ikke_sak_for_fnr"}""",
                SakId.random().toString() to """{"melding":"Fant ingen sak med sak-id'en","kode":"fant_ikke_sak_id"}""",
                "202501011001" to """{"melding":"Fant ingen sak med saksnummeret","kode":"fant_ikke_saksnummer"}""",
            ).forEach { (id, feil) ->
                søkFnrSaksnummerOgSakIdRoute(
                    tac = tac,
                    id = id,
                    forventet = ForventetRespons.json(404, feil, contentType = "application/json; charset=UTF-8"),
                ) shouldBe null
            }
        }
    }

    @Test
    fun `søketekst som verken er fnr, sak-id eller saksnummer gir 400`() {
        withTestApplicationContext { tac ->
            listOf("1234", "abc", "sak_ugyldig", "20251301100x").forEach { id ->
                søkFnrSaksnummerOgSakIdRoute(
                    tac = tac,
                    id = id,
                    forventet = ForventetRespons.json(
                        400,
                        """{"melding":"Søket må være et fødselsnummer (11 siffer), et saksnummer eller en sak-id","kode":"ugyldig_søk"}""",
                        contentType = "application/json; charset=UTF-8",
                    ),
                ) shouldBe null
            }
        }
    }

    @Test
    fun `veileder og utvikler kan åpne sak via sakId og saksnummer`() {
        withTestApplicationContext { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            listOf(ObjectMother.veileder(), ObjectMother.utvikler()).forEach { leserolle ->
                listOf(sak.id.toString(), sak.saksnummer.verdi).forEach { id ->
                    søkFnrSaksnummerOgSakIdRoute(
                        tac = tac,
                        id = id,
                        saksbehandler = leserolle,
                        forventet = ForventetRespons.json(200, """{"saksnummer":"${sak.saksnummer.verdi}","treffPåHistoriskFnr":false}"""),
                    ).shouldNotBeNull()
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(
        value = TilgangsvurderingAvvistÅrsak::class,
        names = ["STRENGT_FORTROLIG", "STRENGT_FORTROLIG_UTLAND", "FORTROLIG", "SKJERMET", "UKJENT"],
    )
    fun `nektet persontilgang kan ikke omgås med en annen oppslagsmåte`(
        årsak: TilgangsvurderingAvvistÅrsak,
    ) {
        withTestApplicationContext { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)
            tac.tilgangsmaskinFakeClient.leggTil(
                sak.fnr,
                Tilgangsvurdering.Avvist(
                    årsak = årsak,
                    begrunnelse = "Tilgang er avvist",
                    metadata = AvvistMetadata(type = "test", avvisningskode = "test", navIdent = "test", brukerIdent = sak.fnr),
                ),
            )

            listOf(ObjectMother.veileder(), ObjectMother.utvikler()).forEach { leserolle ->
                val søkeverdier = if (leserolle.roller.erUtvikler) {
                    listOf(sak.id.toString(), sak.saksnummer.verdi)
                } else {
                    listOf(sak.fnr.verdi, sak.id.toString(), sak.saksnummer.verdi)
                }
                søkeverdier.forEach { id ->
                    søkFnrSaksnummerOgSakIdRoute(
                        tac = tac,
                        id = id,
                        saksbehandler = leserolle,
                        forventet = ForventetRespons(403),
                    ) shouldBe null
                }
                hentSakForSaksnummer(
                    tac = tac,
                    saksnummer = sak.saksnummer,
                    saksbehandler = leserolle,
                    forventet = ForventetRespons(403),
                ) shouldBe null
            }
        }
    }

    /**
     * Brukere uten rolle som gir personinnsyn (i dag UTVIKLER) skal ikke kunne søke opp sak på fnr.
     * Se [no.nav.tiltakspenger.saksbehandling.sak.infra.routes.søkFnrSaksnummerOgSakIdRoute]
     */
    @Test
    fun `bruker uten personinnsyn kan ikke søke opp sak på fnr`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            val sakJson = søkFnrSaksnummerOgSakIdRoute(
                tac = tac,
                id = sak.fnr.verdi,
                saksbehandler = ObjectMother.utvikler(),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
            )
            sakJson shouldBe null
        }
    }
}
