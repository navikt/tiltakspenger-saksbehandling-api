package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.libs.texas.client.TexasIntrospectionResponse
import no.nav.tiltakspenger.saksbehandling.auth.infra.TexasClientFake
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.fixedClock
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.hentSakForSaksnummer
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingKlarTilBehandling
import org.junit.jupiter.api.Test
import org.skyscreamer.jsonassert.JSONAssert
import org.skyscreamer.jsonassert.JSONCompareMode

class HentSakForSaksnummerRouteTest {

    @Test
    fun `standardoppsettet avviser maskintoken`() = withTestApplicationContext { kontekst ->
        kontekst.leggTilBruker("maskin", ObjectMother.systembrukerAlleRoller())
        val respons = client.get("/sak/ugyldig") { bearerAuth("maskin") }
        respons.status shouldBe HttpStatusCode.Forbidden
        JSONAssert.assertEquals(
            """{"melding":"Brukeren er ikke en saksbehandler","kode":"ikke_saksbehandler"}""",
            respons.bodyAsText(),
            JSONCompareMode.STRICT,
        )
    }

    @Test
    fun `standardoppsettet avviser bruker uten autorisert rolle før saksnummer valideres`() = withTestApplicationContext { kontekst ->
        kontekst.leggTilBruker("uten-rolle", ObjectMother.saksbehandlerUtenTilgang())
        val respons = client.get("/sak/ugyldig") { bearerAuth("uten-rolle") }
        respons.status shouldBe HttpStatusCode.Forbidden
        JSONAssert.assertEquals(
            """{"melding":"Saksbehandler må ha minst en autorisert rolle for å aksessere denne ressursen","kode":"mangler_rolle"}""",
            respons.bodyAsText(),
            JSONCompareMode.STRICT,
        )
    }

    @Test
    fun `brukertoken uten NAVident gir 403 før saksnummer valideres`() {
        val texasClient = object : TexasClientFake(fixedClock) {
            override suspend fun introspectToken(token: String, identityProvider: IdentityProvider): TexasIntrospectionResponse {
                val svar = super.introspectToken(token, identityProvider)
                return svar.copy(other = svar.other - "NAVident")
            }
        }
        withTestApplicationContext(texasClient = texasClient) { kontekst ->
            kontekst.leggTilBruker("uten-navident", ObjectMother.saksbehandler())
            val respons = client.get("/sak/ugyldig") { bearerAuth("uten-navident") }
            respons.status shouldBe HttpStatusCode.Forbidden
            JSONAssert.assertEquals(
                """{"melding":"Tokenet mangler claim: NAVident","kode":"ugyldig_token"}""",
                respons.bodyAsText(),
                JSONCompareMode.STRICT,
            )
        }
    }

    /**
     * Veileder og utvikler er leseroller og skal kunne hente en sak på saksnummer.
     */
    @Test
    fun `veileder og utvikler kan hente sak på saksnummer`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = opprettSøknadsbehandlingKlarTilBehandling(tac = tac)

            listOf(ObjectMother.veileder(), ObjectMother.utvikler()).forEach { leserolle ->
                val sakJson = hentSakForSaksnummer(
                    tac = tac,
                    saksnummer = sak.saksnummer,
                    saksbehandler = leserolle,
                )
                sakJson shouldNotBe null
                sakJson!!.getString("saksnummer") shouldBe sak.saksnummer.verdi
            }
        }
    }
}
