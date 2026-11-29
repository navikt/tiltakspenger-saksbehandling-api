package no.nav.tiltakspenger.saksbehandling.infra.setup

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.TilbakekrevingshendelsePolicy
import org.junit.jupiter.api.Test
import java.time.LocalDate

class EnvironmentConfigTest {
    private val lokalKonfigurasjon = object : EnvironmentConfig by Configuration {}

    private val annenKonfigurasjon = object : EnvironmentConfig by Configuration {
        override val environmentProfile = EnvironmentProfile.OTHER_NAIS_CLUSTER
    }

    @Test
    fun `uten cluster brukes provideren for lokalt cluster`() {
        environmentConfigFor(null) { listOf(provider(LOCAL_CLUSTER) { lokalKonfigurasjon }) } shouldBeSameInstanceAs lokalKonfigurasjon
    }

    @Test
    fun `uten cluster og uten lokal provider feiler oppstarten`() {
        shouldThrow<IllegalStateException> {
            environmentConfigFor(null) { emptyList() }
        }.message shouldBe "NAIS_CLUSTER_NAME mangler, og lokal kjøring krever nøyaktig én EnvironmentConfigProvider for lokal fra lokalmodulen, men fant 0."
    }

    @Test
    fun `lokalt cluster krever lokal profil`() {
        shouldThrow<IllegalStateException> {
            environmentConfigFor(LOCAL_CLUSTER) { listOf(provider(LOCAL_CLUSTER) { annenKonfigurasjon }) }
        }.message shouldBe "Konfigurasjonen for clusteret lokal må ha profilen LOCAL, men har OTHER_NAIS_CLUSTER."
    }

    @Test
    fun `testene kjører med den lokale konfigurasjonen fra lokalmodulen`() {
        Configuration.environmentProfile shouldBe EnvironmentProfile.LOCAL
        Configuration.tilbakekrevingshendelsePolicy shouldBe TilbakekrevingshendelsePolicy.BeholdAlle
        Configuration.saksnummerGenerator.generer(LocalDate.of(2021, 1, 1)).verdi shouldBe "202101011001"
    }

    // Valget av ProdConfig testes i DevConfigTest, som har miljøvariablene ProdConfig leser.

    @Test
    fun `et annet cluster får konfigurasjonen fra provideren for clusteret`() {
        val providers = listOf(
            provider("et-annet-cluster") { throw AssertionError("Feil provider") },
            provider("test-cluster") { annenKonfigurasjon },
        )

        environmentConfigFor("test-cluster") { providers } shouldBeSameInstanceAs annenKonfigurasjon
    }

    @Test
    fun `et annet cluster krever nøyaktig én provider`() {
        val treff = provider("test-cluster") { annenKonfigurasjon }
        listOf(
            emptyList<EnvironmentConfigProvider>() to 0,
            listOf(provider("et-annet-cluster") { annenKonfigurasjon }) to 0,
            listOf(treff, treff) to 2,
        ).forEach { (providers, antall) ->
            shouldThrow<IllegalStateException> {
                environmentConfigFor("test-cluster") { providers }
            }.message shouldBe
                "NAIS_CLUSTER_NAME er test-cluster, og det krever nøyaktig én EnvironmentConfigProvider for clusteret, men fant $antall."
        }
    }

    @Test
    fun `provideren kan ikke gi lokal profil`() {
        shouldThrow<IllegalStateException> {
            environmentConfigFor("test-cluster") { listOf(provider("test-cluster") { lokalKonfigurasjon }) }
        }.message shouldBe "Konfigurasjonen for clusteret test-cluster må ha profilen OTHER_NAIS_CLUSTER, men har LOCAL."
    }

    @Test
    fun `provideren kan ikke gi prod-profil`() {
        val medProdProfil = object : EnvironmentConfig by Configuration {
            override val environmentProfile = EnvironmentProfile.PROD
        }

        shouldThrow<IllegalStateException> {
            environmentConfigFor("test-cluster") { listOf(provider("test-cluster") { medProdProfil }) }
        }.message shouldBe "Konfigurasjonen for clusteret test-cluster må ha profilen OTHER_NAIS_CLUSTER, men har PROD."
    }

    private fun provider(
        cluster: String,
        konfigurasjon: () -> EnvironmentConfig,
    ) = object : EnvironmentConfigProvider {
        override val cluster = cluster

        override fun hentConfig() = konfigurasjon()
    }
}
