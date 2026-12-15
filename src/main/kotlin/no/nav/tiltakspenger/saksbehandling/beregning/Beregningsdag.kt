package no.nav.tiltakspenger.saksbehandling.beregning

import no.nav.tiltakspenger.libs.satser.Satsdag
import no.nav.tiltakspenger.libs.satser.Satser
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.IngenReduksjon
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.Reduksjon
import no.nav.tiltakspenger.saksbehandling.beregning.ReduksjonAvYtelsePåGrunnAvFravær.YtelsenFallerBort
import java.time.LocalDate

data class Beregningsdag(
    val beløp: Int,
    val beløpBarnetillegg: Int,
    val prosent: Int,
    val satsdag: Satsdag,
    val dato: LocalDate,
    val antallBarn: AntallBarn,
) {
    init {
        require(dato == satsdag.dato)
        require(beløp >= 0) { "Beløpet kan ikke være negativt - dato: $dato" }
        require(beløpBarnetillegg >= 0) { "Barnetillegget kan ikke være negativt - dato: $dato" }
        if (beløpBarnetillegg > 0) {
            require(antallBarn.value > 0) {
                "Antall barn må være større enn 0 for å få barnetillegg"
            }
        }
        if (beløpBarnetillegg > 0) {
            require(beløp > 0) {
                "Man kan ikke få barnetillegg uten å få hovedytelse"
            }
        }
    }
}

fun beregnDag(
    dato: LocalDate,
    reduksjon: ReduksjonAvYtelsePåGrunnAvFravær,
    antallBarn: AntallBarn,
): Beregningsdag = Satser.sats(dato).let {
    val prosent = when (reduksjon) {
        IngenReduksjon -> 100
        Reduksjon -> 75
        YtelsenFallerBort -> 0
    }
    Beregningsdag(
        beløp = when (reduksjon) {
            IngenReduksjon -> it.sats
            Reduksjon -> it.satsRedusert
            YtelsenFallerBort -> 0
        },
        beløpBarnetillegg = when (reduksjon) {
            IngenReduksjon -> it.satsBarnetillegg * antallBarn.value
            Reduksjon -> it.satsBarnetilleggRedusert * antallBarn.value
            YtelsenFallerBort -> 0
        },
        prosent = prosent,
        satsdag = it,
        dato = dato,
        antallBarn = antallBarn,
    )
}
