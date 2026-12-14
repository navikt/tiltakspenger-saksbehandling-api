package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.underkjenn

import arrow.core.Tuple4
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.httpklient.infra.kall.HttpMethod
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.ktor.test.common.defaultRequestWithAssertions
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettAutomatiskBehandlingKlarTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad

/**
 * Gjelder for både søknadsbehandling og revurdering.
 */
interface UnderkjennRammebehandlingBuilder {

    /**
     * Oppretter ny sak, søknad og behandling.
     * Merk at denne tar behandlingen, før den sender tilbake til saksbehandler.
     * */
    suspend fun ApplicationTestBuilder.underkjenn(
        tac: TestApplicationContext,
        meldingTilSaksbehandler: String = "send_tilbake_begrunnelse",
        beslutter: Saksbehandler = ObjectMother.beslutter(),
    ): Tuple4<Sak, Søknad, RammebehandlingId, String> {
        val (sak, søknad, behandlingId) = sendSøknadsbehandlingTilBeslutning(tac)

        taRammebehandlinger(tac, listOf(sak.id to behandlingId), saksbehandler = beslutter)

        return Tuple4(
            sak,
            søknad,
            behandlingId,
            underkjennForBehandlingId(tac, sak.id, behandlingId, meldingTilSaksbehandler, beslutter),
        )
    }

    suspend fun ApplicationTestBuilder.underkjennAutomatiskSaksbehandletBehandling(
        tac: TestApplicationContext,
        meldingTilSaksbehandler: String = "send_tilbake_begrunnelse",
        beslutter: Saksbehandler = ObjectMother.beslutter(),
    ): Tuple4<Sak, Søknad, RammebehandlingId, String> {
        val (sak, søknad, behandling) = opprettAutomatiskBehandlingKlarTilBeslutning(tac)

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to behandling.id), saksbehandler = beslutter)

        return Tuple4(
            sak,
            søknad,
            behandling.id,
            underkjennForBehandlingId(tac, sak.id, behandling.id, meldingTilSaksbehandler, beslutter),
        )
    }

    /** Forventer at det allerede finnes en behandling med status `UNDER_BESLUTNING` */
    suspend fun ApplicationTestBuilder.underkjennForBehandlingId(
        tac: TestApplicationContext,
        sakId: SakId,
        behandlingId: RammebehandlingId,
        meldingTilSaksbehandler: String = "send_tilbake_begrunnelse",
        beslutter: Saksbehandler = ObjectMother.beslutter(),
    ): String {
        val jwt = tac.lagToken()
        tac.leggTilBruker(jwt, beslutter)
        defaultRequestWithAssertions(
            HttpMethod.POST,
            "/sak/$sakId/behandling/$behandlingId/underkjenn",
            jwt = jwt,
            forventet = ForventetRespons(status = 200),
            body = """{"meldingTilSaksbehandler": "$meldingTilSaksbehandler"}""",
        ).apply {
            val bodyAsText = this.body
            return bodyAsText
        }
    }
}
