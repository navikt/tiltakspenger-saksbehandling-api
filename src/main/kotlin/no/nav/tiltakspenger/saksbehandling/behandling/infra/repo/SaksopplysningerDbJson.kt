package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import no.nav.tiltakspenger.libs.json.deserialize
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengeperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengesøknader
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Saksopplysninger
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Tiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.TiltaksdeltakelseDb
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.TiltaksdeltakelseSomFratarRettDbJson
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.toDbJson
import java.time.LocalDate
import java.time.LocalDateTime

private data class SaksopplysningerDbJson(
    val fødselsdato: String,
    // TODO jah: Rename til tiltaksdeltakelse
    val tiltaksdeltagelse: List<TiltaksdeltakelseDb>,
    // Mangler i saksopplysninger lagret før tiltaksdeltakelser som fratar rett ble tatt med.
    val tiltaksdeltakelserSomFratarRett: List<TiltaksdeltakelseSomFratarRettDbJson>? = null,
    val ytelser: YtelserDbJson,
    val tiltakspengevedtakFraArena: TiltakspengevedtakFraArenaDbJson,
    // Mangler i saksopplysninger lagret før dagpenger ble tatt med.
    val dagpenger: DagpengeperioderDbJson? = null,
    // Mangler i saksopplysninger lagret før dagpengesøknader ble tatt med.
    val dagpengesøknader: DagpengesøknaderDbJson? = null,
    val oppslagstidspunkt: LocalDateTime,
)

fun Saksopplysninger.toDbJson(): String {
    return SaksopplysningerDbJson(
        fødselsdato = fødselsdato.toString(),
        tiltaksdeltagelse = tiltaksdeltakelser.map { it.toDbJson() },
        tiltaksdeltakelserSomFratarRett = tiltaksdeltakelserSomFratarRett.map { it.toDbJson() },
        ytelser = ytelser.toDbJson(),
        tiltakspengevedtakFraArena = tiltakspengevedtakFraArena.toDbJson(),
        dagpenger = dagpenger.toDbJson(),
        dagpengesøknader = dagpengesøknader.toDbJson(),
        oppslagstidspunkt = oppslagstidspunkt,
    ).let { serialize(it) }
}

fun String.toSaksopplysninger(): Saksopplysninger {
    val dbJson = deserialize<SaksopplysningerDbJson>(this)
    return Saksopplysninger(
        fødselsdato = LocalDate.parse(dbJson.fødselsdato),
        tiltaksdeltakelser = Tiltaksdeltakelser(dbJson.tiltaksdeltagelse.map { it.toDomain() }),
        tiltaksdeltakelserSomFratarRett = dbJson.tiltaksdeltakelserSomFratarRett?.map { it.toDomain() } ?: emptyList(),
        ytelser = dbJson.ytelser.toDomain(),
        tiltakspengevedtakFraArena = dbJson.tiltakspengevedtakFraArena.toDomain(),
        dagpenger = when (val dagpenger = dbJson.dagpenger) {
            null -> Dagpengeperioder.BehandletFørFeature
            else -> dagpenger.toDomain()
        },
        dagpengesøknader = when (val dagpengesøknader = dbJson.dagpengesøknader) {
            null -> Dagpengesøknader.BehandletFørFeature
            else -> dagpengesøknader.toDomain()
        },
        oppslagstidspunkt = dbJson.oppslagstidspunkt,
    )
}
