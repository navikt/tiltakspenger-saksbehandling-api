package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.brev

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.forhåndsvisVedtaksbrevForMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgForhåndsvisVedtaksbrevForMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import org.junit.jupiter.api.Test

class ForhåndsvisVedtaksbrevForMeldekortbehandlingTest {
    @Test
    fun `kan forhåndsvise vedtaksbrev`() {
        withTestApplicationContext { tac ->
            iverksettSøknadsbehandlingOgForhåndsvisVedtaksbrevForMeldekortbehandling(
                tac = tac,
            )!!
        }
    }

    @Test
    fun `kan ikke forhåndsvise vedtaksbrev uten meldeperioder`() {
        withTestApplicationContext { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val (_, meldekortbehandling) = opprettMeldekortbehandlingForSakId(
                tac = tac,
                sakId = sak.id,
                kjedeIder = emptyList(),
            )!!

            forhåndsvisVedtaksbrevForMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                meldeperioder = emptyList(),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
            ) shouldBe null
        }
    }
}
