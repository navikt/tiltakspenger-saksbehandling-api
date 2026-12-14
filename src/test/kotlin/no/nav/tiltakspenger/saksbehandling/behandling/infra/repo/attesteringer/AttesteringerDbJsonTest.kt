package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.attesteringer

import io.kotest.assertions.json.shouldEqualJson
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.saksbehandling.common.januarDateTime
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.felles.AttesteringId
import no.nav.tiltakspenger.saksbehandling.felles.Attesteringer
import no.nav.tiltakspenger.saksbehandling.felles.toAttesteringer
import org.junit.jupiter.api.Test

class AttesteringerDbJsonTest {

    private val sendt = Attestering.SendtTilBeslutning(
        id = AttesteringId.fromString("att_01J00000000000000000000001"),
        tidspunkt = 1.januarDateTime(2025),
        utførtAv = "Z12345",
        meldingTilBeslutter = "Se på barnetillegget".toNonBlankString(),
    )
    private val sendtTilbake = Attestering.SendtTilbake(
        id = AttesteringId.fromString("att_01J00000000000000000000002"),
        tidspunkt = 1.januarDateTime(2025).plusHours(1),
        utførtAv = "B12345",
        meldingTilSaksbehandler = "Feil periode".toNonBlankString(),
    )
    private val godkjent = Attestering.Godkjent(
        id = AttesteringId.fromString("att_01J00000000000000000000003"),
        tidspunkt = 1.januarDateTime(2025).plusHours(2),
        utførtAv = "B12345",
        meldingTilSaksbehandler = null,
    )

    @Test
    fun `lagrer og leser attesteringene`() {
        val attesteringer = Attesteringer(listOf(sendt, sendtTilbake, godkjent))

        attesteringer.toDbJson().shouldEqualJson(
            """
            {
              "attesteringer": [
                {"id": "att_01J00000000000000000000001", "status": "SENDT_TIL_BESLUTNING", "tidspunkt": "2025-01-01T12:00:00", "utførtAv": "Z12345", "meldingTilBeslutter": "Se på barnetillegget", "meldingTilSaksbehandler": null},
                {"id": "att_01J00000000000000000000002", "status": "SENDT_TILBAKE", "tidspunkt": "2025-01-01T13:00:00", "utførtAv": "B12345", "meldingTilBeslutter": null, "meldingTilSaksbehandler": "Feil periode"},
                {"id": "att_01J00000000000000000000003", "status": "GODKJENT", "tidspunkt": "2025-01-01T14:00:00", "utførtAv": "B12345", "meldingTilBeslutter": null, "meldingTilSaksbehandler": null}
              ]
            }
            """.trimIndent(),
        )
        attesteringer.toDbJson().toAttesteringer().toAttesteringer() shouldBe attesteringer
    }

    @Test
    fun `tom attesteringer`() {
        """{"attesteringer": []}""".toAttesteringer().toAttesteringer() shouldBe Attesteringer.empty()
    }

    @Test
    fun `lagrer og leser attesteringer med og uten tekst`() {
        val attesteringer = Attesteringer(
            listOf(
                sendt.copy(meldingTilBeslutter = null),
                sendtTilbake.copy(meldingTilSaksbehandler = null),
                godkjent.copy(meldingTilSaksbehandler = "Ser bra ut".toNonBlankString()),
            ),
        )

        attesteringer.toDbJson().toAttesteringer().toAttesteringer() shouldBe attesteringer
    }
}
