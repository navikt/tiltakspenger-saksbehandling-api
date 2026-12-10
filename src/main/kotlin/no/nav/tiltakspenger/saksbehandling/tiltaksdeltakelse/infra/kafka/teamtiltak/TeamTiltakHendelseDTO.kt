package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue
import com.fasterxml.jackson.annotation.JsonFormat
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseId
import java.time.LocalDate
import java.util.UUID

/**
 * Et utvalg av feltene i avtalemeldingen fra Team Tiltak (`AvtaleMelding` i tiltaksgjennomforing-api).
 * [tiltakstype] er tiltakstypen slik Team Tiltak oppgir den, f.eks. `MIDLERTIDIG_LONNSTILSKUDD`.
 * [deltakerFnr] er personopplysning og maskeres i [toString] for å hindre lekkasje i vanlige logger.
 * Alle meldinger på topicen leses, også for brukere vi ikke kjenner.
 * Ukjente enum-verdier leses derfor som `UKJENT`, og [deltakerFnr] og [tiltakstype] kan mangle, slik at en endring i kontrakten ikke stopper consumeren.
 */
data class TeamTiltakHendelseDTO(
    val avtaleId: UUID,
    @param:JsonFormat(with = [JsonFormat.Feature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE])
    val hendelseType: HendelseType,
    @param:JsonFormat(with = [JsonFormat.Feature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE])
    val avtaleStatus: AvtaleStatus,
    val startDato: LocalDate?,
    val sluttDato: LocalDate?,
    val stillingprosent: Double?,
    val antallDagerPerUke: Double?,
    val feilregistrert: Boolean,
    val deltakerFnr: String?,
    val tiltakstype: String?,
) : Personopplysning {
    override fun begrunnelse(): String =
        "Avtalemelding fra Team Tiltak inneholder fødselsnummer og opplysninger om brukers tiltaksdeltakelse."

    /**
     * Om tiltaket fratar retten til tiltakspenger (lønnstilskudd).
     * Speiler tiltakstypene fra Team Tiltak som fratar rett i libs (`teamTiltakkoderSomFratarRett`), som ikke er tilgjengelig herfra.
     * Jobben klassifiserer deltakelsen på nytt med libs når nå-tilstanden hentes fra tiltakshistorikk.
     */
    fun erTiltakSomFratarRett(): Boolean = tiltakstype in TILTAKSTYPER_SOM_FRATAR_RETT

    override fun toString(): String =
        "TeamTiltakHendelseDTO(avtaleId=$avtaleId, hendelseType=$hendelseType, avtaleStatus=$avtaleStatus, startDato=$startDato, " +
            "sluttDato=$sluttDato, stillingprosent=$stillingprosent, antallDagerPerUke=$antallDagerPerUke, feilregistrert=$feilregistrert, " +
            "deltakerFnr=${deltakerFnr?.let { "*****" }}, tiltakstype=$tiltakstype)"

    enum class AvtaleStatus {
        PÅBEGYNT,
        MANGLER_GODKJENNING,
        KLAR_FOR_OPPSTART,
        GJENNOMFØRES,
        AVSLUTTET,
        AVBRUTT,
        ANNULLERT,

        @JsonEnumDefaultValue
        UKJENT,
    }

    enum class HendelseType {
        OPPRETTET,
        OPPRETTET_AV_ARENA,
        GODKJENT_AV_ARBEIDSGIVER,
        GODKJENT_AV_VEILEDER,
        GODKJENT_AV_DELTAKER,
        SIGNERT_AV_MENTOR,
        GODKJENT_PAA_VEGNE_AV,
        GODKJENT_PAA_VEGNE_AV_DELTAKER_OG_ARBEIDSGIVER,
        GODKJENT_PAA_VEGNE_AV_ARBEIDSGIVER,
        GODKJENNINGER_OPPHEVET_AV_ARBEIDSGIVER,
        GODKJENNINGER_OPPHEVET_AV_VEILEDER,
        DELT_MED_DELTAKER,
        DELT_MED_ARBEIDSGIVER,
        DELT_MED_MENTOR,
        ENDRET,
        ENDRET_AV_ARENA,
        AVBRUTT,
        ANNULLERT,
        LÅST_OPP,
        GJENOPPRETTET,
        OPPRETTET_AV_ARBEIDSGIVER,
        NY_VEILEDER,
        AVTALE_FORDELT,
        TILSKUDDSPERIODE_AVSLATT,
        TILSKUDDSPERIODE_GODKJENT,
        AVTALE_FORKORTET,
        AVTALE_FORKORTET_AV_ARENA,
        AVTALE_FORLENGET,
        AVTALE_FORLENGET_AV_ARENA,
        MÅL_ENDRET,
        INKLUDERINGSTILSKUDD_ENDRET,
        OM_MENTOR_ENDRET,
        TILSKUDDSBEREGNING_ENDRET,
        KONTAKTINFORMASJON_ENDRET,
        STILLINGSBESKRIVELSE_ENDRET,
        KID_OG_KONTONUMMER_ENDRET,
        OPPFØLGING_OG_TILRETTELEGGING_ENDRET,
        AVTALE_INNGÅTT,
        REFUSJON_KLAR,
        REFUSJON_KLAR_REVARSEL,
        REFUSJON_FRIST_FORLENGET,
        REFUSJON_KORRIGERT,
        VARSLER_SETT,
        AVTALE_SLETTET,
        GODKJENT_FOR_ETTERREGISTRERING,
        FJERNET_ETTERREGISTRERING,
        STATUSENDRING,
        DELTAKERS_GODKJENNING_OPPHEVET_AV_VEILEDER,
        DELTAKERS_GODKJENNING_OPPHEVET_AV_ARBEIDSGIVER,
        ARBEIDSGIVERS_GODKJENNING_OPPHEVET_AV_VEILEDER,
        UTLOPER_OM_1_UKE,
        UTLOPER_OM_24_TIMER,
        OPPFØLGING_AV_TILTAK_KREVES,
        OPPFØLGING_AV_TILTAK_UTFØRT,
        PATCH,
        OPPDATERTE_AVTALEKRAV,

        @JsonEnumDefaultValue
        UKJENT,
    }

    companion object {
        private val TILTAKSTYPER_SOM_FRATAR_RETT = setOf(
            "MIDLERTIDIG_LONNSTILSKUDD",
            "VARIG_LONNSTILSKUDD",
            "FIREARIG_LONNSTILSKUDD",
        )
    }

    fun tilTiltaksdeltakerHendelse(sakId: SakId, tiltaksdeltakerId: TiltaksdeltakerId) =
        TiltaksdeltakerHendelse(
            id = TiltaksdeltakerHendelseId.random(),
            eksternDeltakerId = avtaleId.toString(),
            sakId = sakId,
            internDeltakerId = tiltaksdeltakerId,
        )
}
