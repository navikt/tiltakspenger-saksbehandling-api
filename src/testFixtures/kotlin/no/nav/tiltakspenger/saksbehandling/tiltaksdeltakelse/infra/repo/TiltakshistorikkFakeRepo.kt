package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo

import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltaksdeltakelseRelevant
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltakshistorikkRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.Tiltakshistorikkinnslag
import java.util.concurrent.CopyOnWriteArrayList

class TiltakshistorikkFakeRepo : TiltakshistorikkRepo {
    private val data = CopyOnWriteArrayList<Tiltakshistorikkinnslag>()

    override fun lagre(innslag: Tiltakshistorikkinnslag, sessionContext: SessionContext) {
        data.add(innslag)
    }

    /** Gir verdien slik Postgres-repoet ville lest den tilbake, uten tittel og arrangør. */
    override fun hentSisteVerdi(
        tiltaksdeltakerId: TiltaksdeltakerId,
        sessionContext: SessionContext,
    ): TiltaksdeltakelseRelevant? =
        data.filter { it.tiltaksdeltakerId == tiltaksdeltakerId }
            .maxWithOrNull(compareBy<Tiltakshistorikkinnslag> { it.innhentet }.thenBy { it.id.toString() })
            ?.verdi
            ?.tilNåtilstandDbJson()
            ?.tilDomene()

    override fun hentForSakId(sakId: SakId, sessionContext: SessionContext?): List<Tiltakshistorikkinnslag> =
        data.filter { it.sakId == sakId }.sortedWith(compareBy<Tiltakshistorikkinnslag> { it.innhentet }.thenBy { it.id.toString() })
}
