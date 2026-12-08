package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.akkumulator

import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.json.objectMapper
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.route.SakDTOJson
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.sak.Sak

/**
 * Route: [no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.settMeldekortAkkumulatorRoute]
 */
interface SettMeldekortAkkumulatorBuilder {

    /** Forventer at meldekortbehandlingen er under behandling hos [saksbehandler]. */
    suspend fun ApplicationTestBuilder.settMeldekortAkkumulator(
        tac: TestApplicationContext,
        sakId: SakId,
        meldekortId: MeldekortId,
        erAkkumulator: Boolean,
        saksbehandler: Saksbehandler = ObjectMother.saksbehandler(),
        forventet: ForventetRespons? = ForventetRespons(200, contentType = "application/json; charset=UTF-8"),
    ): Triple<Sak, Meldekortbehandling, SakDTOJson>? {
        val jwt = tac.lagToken()
        tac.leggTilBruker(jwt, saksbehandler)
        defaultRequestWithAssertions(
            HttpMethod.PATCH,
            "/sak/$sakId/meldekort/$meldekortId/akkumulator",
            jwt = jwt,
            forventet = forventet,
            body = """{ "erAkkumulator": $erAkkumulator }""",
        ).apply {
            if (statusCode != 200) return null
            val jsonObject: SakDTOJson = objectMapper.readTree(body)
            val oppdatertSak = tac.sakContext.sakRepo.hentForSakId(sakId)!!
            return Triple(
                oppdatertSak,
                oppdatertSak.hentMeldekortbehandling(meldekortId)!!,
                jsonObject,
            )
        }
    }
}
