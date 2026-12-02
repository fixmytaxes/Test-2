// Teilstrecken: Vorbelegung neuer Strecken, Rückreise und Abgleich mit Reiseziel/Startpunkt.
import type { Einstellungen, Ort, Reise, Richtung, Teilstrecke, Verkehrsmittel } from '../types';
import { nachAbfahrt } from './dates';
import { VERKEHRSMITTEL } from './defaults';
import { normalize, uid } from './util';

/** Startadresse der Reise (Firmensitz, Wohnung oder abweichende Adresse) mit vollständiger Anschrift */
export function startOrt(r: Reise, e: Einstellungen): Ort {
  if (r.start.typ === 'abweichend' && r.start.ort) return vollOrt(r.start.ort);
  if (r.start.typ === 'wohnung') return { bezeichnung: 'Wohnung', strasse: e.wohnung.strasse, plz: e.wohnung.plz, ort: e.wohnung.ort, land: e.wohnung.land || 'DE' };
  return { bezeichnung: e.firma.name || 'Firmensitz', strasse: e.firma.strasse, plz: e.firma.plz, ort: e.firma.ort, land: e.firma.land || 'DE' };
}

/** Kopie eines Orts mit allen Adressteilen */
export const vollOrt = (o: Ort): Ort => ({
  bezeichnung: o.bezeichnung?.trim() || undefined,
  strasse: o.strasse ?? '',
  plz: o.plz ?? '',
  ort: o.ort ?? '',
  land: o.land || 'DE',
});

const gleich = (a: Ort, b: Ort) => normalize(`${a.strasse ?? ''}|${a.plz ?? ''}|${a.ort}|${a.land || 'DE'}`) === normalize(`${b.strasse ?? ''}|${b.plz ?? ''}|${b.ort}|${b.land || 'DE'}`);
const leer = (o: Ort) => !o.ort?.trim() && !o.strasse?.trim();

/**
 * Neue Teilstrecke. Die erste Strecke übernimmt Startpunkt und Reiseziel mit vollständiger Anschrift.
 * Weitere Strecken beginnen am Ziel der vorherigen und führen – solange es noch nicht erreicht ist –
 * zum Reiseziel (Hinreise) bzw. zurück zum Startpunkt (Rückreise). Alles bleibt änderbar.
 */
export function neueStrecke(r: Reise, e: Einstellungen, richtung?: Richtung): Teilstrecke {
  const sorted = [...r.strecken].sort(nachAbfahrt);
  const prev = sorted[sorted.length - 1];
  const vm: Verkehrsmittel = prev?.verkehrsmittel ?? 'pkw';
  const info = VERKEHRSMITTEL[vm];
  const start = startOrt(r, e);
  const ziel = vollOrt(r.ziel);
  const ri = richtung ?? prev?.richtung ?? 'hin';
  let nach: Ort = { ort: '', land: r.ziel.land || 'DE' };
  if (!prev) nach = ziel;
  else if (ri === 'hin' && !gleich(prev.nach, ziel) && !leer(ziel)) nach = ziel;
  else if (ri === 'rueck' && !gleich(prev.nach, start) && !leer(start)) nach = start;
  return {
    id: uid(),
    richtung: ri,
    von: prev ? vollOrt(prev.nach) : start,
    nach,
    verkehrsmittel: vm,
    abfahrt: prev?.ankunft ?? '',
    ankunft: '',
    kostenart: info.kostenart,
    betraege: [],
    bezahlt: 'privat',
    belege: [],
  };
}

/**
 * Ändern sich Reiseziel oder Startpunkt, ziehen Teilstrecken mit, die noch die bisherige Adresse
 * enthalten (also nicht abweichend geändert wurden).
 */
export function streckenAbgleichen(alt: Reise, neu: Reise, e: Einstellungen): Reise {
  const paare: [Ort, Ort][] = [];
  const s0 = startOrt(alt, e);
  const s1 = startOrt(neu, e);
  if (!gleich(s0, s1)) paare.push([s0, s1]);
  if (!gleich(alt.ziel, neu.ziel) || (alt.ziel.bezeichnung ?? '') !== (neu.ziel.bezeichnung ?? '')) paare.push([alt.ziel, neu.ziel]);
  if (!paare.length || !neu.strecken.length) return neu;
  const ersteHin = [...neu.strecken].filter((x) => x.richtung === 'hin').sort(nachAbfahrt)[0];
  const ersetze = (o: Ort, istErste: boolean): Ort => {
    for (const [a, b] of paare) {
      // leere Felder der ersten Strecke werden ebenfalls befüllt
      if ((!leer(a) && gleich(o, a)) || (istErste && leer(o) && leer(a))) return vollOrt(b);
    }
    return o;
  };
  return {
    ...neu,
    strecken: neu.strecken.map((x) => ({ ...x, von: ersetze(x.von, x === ersteHin), nach: ersetze(x.nach, x === ersteHin) })),
  };
}

/** Legt die Rückreise als umgekehrte Hinreise an */
export function rueckreise(r: Reise): Teilstrecke[] {
  const hin = r.strecken.filter((s) => s.richtung === 'hin').sort(nachAbfahrt);
  return hin.reverse().map((s) => ({
    id: uid(),
    richtung: 'rueck' as const,
    von: { ...s.nach },
    nach: { ...s.von },
    verkehrsmittel: s.verkehrsmittel,
    abfahrt: '',
    ankunft: '',
    kostenart: s.kostenart,
    km: s.kostenart === 'km' ? s.km : undefined,
    betraege: s.kostenart === 'beleg' ? [{ ust: s.betraege[0]?.ust ?? VERKEHRSMITTEL[s.verkehrsmittel].ust, bruttoCent: 0 }] : [],
    bezahlt: s.bezahlt,
    belege: [],
  }));
}

