package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import arrow.core.nonEmptyListOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengesøknader
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * **Enhetstest framfor e2e, bevisst valgt.**
 * `BehandletFørFeature` finnes per definisjon kun på rader som ble skrevet før funksjonaliteten kom, og kan ikke produseres av noen prodsti i dag.
 * Mappingen rører ikke postgres.
 *
 * Testen pinner **de faktiske databaseverdiene**, ikke bare rundturen.
 * Et navnebytte i begge retninger samtidig ville ikke slått ut i en ren rundtur.
 */
class DagpengesøknaderDbJsonTest {

    private val oppslagstidspunkt = LocalDateTime.parse("2025-01-20T10:00:00")

    private fun treff(
        tilstand: Dagpengesøknad.Tilstand = Dagpengesøknad.Tilstand.FERDIG,
        utfall: String? = "Innvilgelse",
    ) = Dagpengesøknader.Treff(
        value = nonEmptyListOf(
            Dagpengesøknad(
                søknadId = UUID.fromString("11111111-1111-1111-1111-111111111111"),
                innsendt = LocalDateTime.parse("2025-01-02T09:30:00"),
                tilstand = tilstand,
                utfall = utfall,
            ),
        ),
        oppslagstidspunkt = oppslagstidspunkt,
    )

    @Test
    fun `typene lagres med sitt avtalte navn`() {
        treff().toDbJson().type.name shouldBe "Treff"
        Dagpengesøknader.IngenTreff(oppslagstidspunkt).toDbJson().type.name shouldBe "IngenTreff"
        Dagpengesøknader.IkkeBehandlingsgrunnlag.toDbJson().type.name shouldBe "IkkeBehandlingsgrunnlag"
        Dagpengesøknader.BehandletFørFeature.toDbJson().type.name shouldBe "BehandletFørFeature"
    }

    @Test
    fun `tilstandene lagres med sitt avtalte navn`() {
        Dagpengesøknad.Tilstand.entries.associateWith {
            treff(tilstand = it).toDbJson().søknader.single().tilstand
        } shouldBe mapOf(
            Dagpengesøknad.Tilstand.INNSENDT to "INNSENDT",
            Dagpengesøknad.Tilstand.UNDER_BEHANDLING to "UNDER_BEHANDLING",
            Dagpengesøknad.Tilstand.FERDIG to "FERDIG",
            Dagpengesøknad.Tilstand.AVBRUTT to "AVBRUTT",
        )
    }

    @Test
    fun `typene leses tilbake fra lagret verdi`() {
        listOf(
            treff(),
            treff(tilstand = Dagpengesøknad.Tilstand.INNSENDT, utfall = null),
            Dagpengesøknader.IngenTreff(oppslagstidspunkt),
            Dagpengesøknader.IkkeBehandlingsgrunnlag,
            Dagpengesøknader.BehandletFørFeature,
        ).forEach {
            it.toDbJson().toDomain() shouldBe it
        }
    }

    @Test
    fun `tilstandene leses tilbake fra lagret verdi`() {
        Dagpengesøknad.Tilstand.entries.forEach { tilstand ->
            treff(tilstand = tilstand).toDbJson().toDomain().single().tilstand shouldBe tilstand
        }
    }

    @Test
    fun `ukjent tilstand i databasen kaster`() {
        shouldThrow<IllegalStateException> {
            DagpengesøknaderDbJson.DagpengesøknadDbJson(
                søknadId = UUID.randomUUID(),
                innsendt = LocalDateTime.parse("2025-01-02T09:30:00"),
                tilstand = "UKJENT",
                utfall = null,
            ).toDomain()
        }
    }
}
