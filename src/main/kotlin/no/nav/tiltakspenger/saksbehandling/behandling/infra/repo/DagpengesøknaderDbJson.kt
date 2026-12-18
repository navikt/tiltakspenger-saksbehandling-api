package no.nav.tiltakspenger.saksbehandling.behandling.infra.repo

import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.Dagpengesøknader
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import java.time.LocalDateTime
import java.util.UUID

data class DagpengesøknaderDbJson(
    val søknader: List<DagpengesøknadDbJson>,
    val type: Type,
    val oppslagstidspunkt: LocalDateTime?,
) {
    enum class Type {
        Treff,
        IngenTreff,
        IkkeBehandlingsgrunnlag,
        BehandletFørFeature,
    }

    data class DagpengesøknadDbJson(
        val søknadId: UUID,
        val innsendt: LocalDateTime,
        val tilstand: String,
        val utfall: String?,
    ) {
        fun toDomain(): Dagpengesøknad {
            return Dagpengesøknad(
                søknadId = søknadId,
                innsendt = innsendt,
                tilstand = when (tilstand) {
                    "INNSENDT" -> Dagpengesøknad.Tilstand.INNSENDT
                    "UNDER_BEHANDLING" -> Dagpengesøknad.Tilstand.UNDER_BEHANDLING
                    "FERDIG" -> Dagpengesøknad.Tilstand.FERDIG
                    "AVBRUTT" -> Dagpengesøknad.Tilstand.AVBRUTT
                    else -> throw IllegalStateException("Ukjent tilstand for dagpengesøknad i databasen: $tilstand")
                },
                utfall = utfall,
            )
        }
    }

    fun toDomain(): Dagpengesøknader {
        return when (type) {
            Type.Treff -> Dagpengesøknader.Treff(
                value = søknader.map { it.toDomain() }.toNonEmptyListOrNull()!!,
                oppslagstidspunkt = oppslagstidspunkt!!,
            )

            Type.IngenTreff -> Dagpengesøknader.IngenTreff(
                oppslagstidspunkt = oppslagstidspunkt!!,
            )

            Type.IkkeBehandlingsgrunnlag -> Dagpengesøknader.IkkeBehandlingsgrunnlag

            Type.BehandletFørFeature -> Dagpengesøknader.BehandletFørFeature
        }
    }
}

fun Dagpengesøknader.toDbJson(): DagpengesøknaderDbJson {
    return DagpengesøknaderDbJson(
        søknader = this.value.map { it.toDbJson() },
        type = when (this) {
            is Dagpengesøknader.BehandletFørFeature -> DagpengesøknaderDbJson.Type.BehandletFørFeature
            is Dagpengesøknader.IkkeBehandlingsgrunnlag -> DagpengesøknaderDbJson.Type.IkkeBehandlingsgrunnlag
            is Dagpengesøknader.IngenTreff -> DagpengesøknaderDbJson.Type.IngenTreff
            is Dagpengesøknader.Treff -> DagpengesøknaderDbJson.Type.Treff
        },
        oppslagstidspunkt = this.oppslagstidspunkt,
    )
}

fun Dagpengesøknad.toDbJson(): DagpengesøknaderDbJson.DagpengesøknadDbJson {
    return DagpengesøknaderDbJson.DagpengesøknadDbJson(
        søknadId = søknadId,
        innsendt = innsendt,
        tilstand = when (tilstand) {
            Dagpengesøknad.Tilstand.INNSENDT -> "INNSENDT"
            Dagpengesøknad.Tilstand.UNDER_BEHANDLING -> "UNDER_BEHANDLING"
            Dagpengesøknad.Tilstand.FERDIG -> "FERDIG"
            Dagpengesøknad.Tilstand.AVBRUTT -> "AVBRUTT"
        },
        utfall = utfall,
    )
}
