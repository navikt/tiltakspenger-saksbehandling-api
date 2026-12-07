package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate
import java.util.UUID

class TeamTiltakHendelseDTOTest {

    private val fnr = Fnr.random().verdi

    private fun hendelse(tiltakstype: String?) = TeamTiltakHendelseDTO(
        avtaleId = UUID.randomUUID(),
        hendelseType = TeamTiltakHendelseDTO.HendelseType.ENDRET,
        avtaleStatus = TeamTiltakHendelseDTO.AvtaleStatus.GJENNOMFØRES,
        startDato = LocalDate.of(2025, 1, 1),
        sluttDato = LocalDate.of(2025, 3, 31),
        stillingprosent = 100.0,
        antallDagerPerUke = 5.0,
        feilregistrert = false,
        deltakerFnr = fnr,
        tiltakstype = tiltakstype,
    )

    /** Skal være de samme tiltakstypene som fratar rett i libs (`teamTiltakkoderSomFratarRett`). */
    @ParameterizedTest
    @CsvSource(
        "MIDLERTIDIG_LONNSTILSKUDD, true",
        "VARIG_LONNSTILSKUDD, true",
        "FIREARIG_LONNSTILSKUDD, true",
        "ARBEIDSTRENING, false",
        "MENTOR, false",
        "VTAO, false",
        ", false",
    )
    fun `klassifiserer tiltak som fratar rett`(tiltakstype: String?, fratarRett: Boolean) {
        hendelse(tiltakstype).erTiltakSomFratarRett() shouldBe fratarRett
    }

    @Test
    fun `fødselsnummeret logges ikke`() {
        hendelse("MIDLERTIDIG_LONNSTILSKUDD").toString() shouldNotContain fnr
    }
}
