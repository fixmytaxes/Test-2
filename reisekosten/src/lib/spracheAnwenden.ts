// Übernimmt die aus der Spracheingabe erkannten Angaben in eine Reise. Ortsnamen werden – wenn
// Adressvorschläge aktiv sind – über den Adressdienst aufgelöst (z. B. „Innsbruck“ → Österreich).
import type { Einstellungen, Kosten, Ort, Reise, Teilstrecke, Uebernachtung } from '../types';
import { countryName } from '../data/countries';
import { ersterOrt } from './adressen';
import { addDays, fmtDate, nachAbfahrt, today } from './dates';
import { VERKEHRSMITTEL } from './defaults';
import { fmtEUR } from './money';
import type { Erkannt, ErkannteStrecke } from './sprache';
import { landFuerOrt } from './sprache';
import { rueckreise, startOrt, vollOrt } from './strecken';
import { clone, normalize, uid } from './util';

export type PunktKey = 'name' | 'anlass' | 'ziel' | 'start' | 'hin' | 'rueck' | 'hotel' | 'kosten' | 'kostenstelle';

export interface Punkt {
  key: PunktKey;
  label: string;
  wert: string;
  /** vorausgewählt, wenn das Feld in der Reise noch leer ist */
  vorgewaehlt: boolean;
}

export async function orteAufloesen(erk: Erkannt, e: Einstellungen): Promise<Map<string, Ort>> {
  const namen = new Set<string>();
  if (erk.zielOrt) namen.add(erk.zielOrt);
  if (erk.start?.typ === 'ort' && erk.start.ort) namen.add(erk.start.ort);
  for (const s of [...erk.hin, ...erk.rueck]) {
    if (s.von && s.von !== '__start__') namen.add(s.von);
    if (s.nach !== '__start__') namen.add(s.nach);
  }
  const orte = new Map<string, Ort>();
  await Promise.all(
    [...namen].map(async (name) => {
      const hinweisLand = landFuerOrt(name) ?? (name === erk.zielOrt ? erk.zielLand : undefined);
      const online = await ersterOrt(name, e, hinweisLand);
      orte.set(name, online ?? { ort: name, land: hinweisLand ?? 'DE' });
    }),
  );
  return orte;
}

const ortName = (o?: Ort) => (o ? `${o.bezeichnung ? o.bezeichnung + ', ' : ''}${o.ort}${o.land && o.land !== 'DE' ? ` (${countryName(o.land)})` : ''}` : '');
const zeit = (d?: string, z?: string) => (d ? `${fmtDate(d)}${z ? ', ' + z + ' Uhr' : ''}` : z ? `${z} Uhr` : 'Datum offen');

function streckeText(s: ErkannteStrecke, orte: Map<string, Ort>, start: string): string {
  const name = (n?: string) => (!n ? start : n === '__start__' ? start : orte.get(n)?.ort ?? n);
  const vm = s.vm ? VERKEHRSMITTEL[s.vm].kurz : 'Verkehrsmittel offen';
  const extra = [s.km ? `${s.km} km` : '', s.preisCent ? fmtEUR(s.preisCent) : ''].filter(Boolean).join(', ');
  return `${vm}: ${name(s.von)} → ${name(s.nach)}${extra ? ` (${extra})` : ''}`;
}

export function vorschau(erk: Erkannt, r: Reise, orte: Map<string, Ort>, e?: Einstellungen): Punkt[] {
  const p: Punkt[] = [];
  const gleicherOrt = (a?: string, b?: string) => !!a && !!b && normalize(a) === normalize(b);
  const genannt = erk.start?.typ === 'ort' && erk.start.ort ? orte.get(erk.start.ort)?.ort ?? erk.start.ort : undefined;
  const startText =
    erk.start?.typ === 'wohnung'
      ? 'Wohnung'
      : genannt
        ? gleicherOrt(genannt, e?.firma.ort)
          ? `Firmensitz (${genannt})`
          : gleicherOrt(genannt, e?.wohnung.ort)
            ? `Wohnung (${genannt})`
            : ortName(orte.get(erk.start!.ort!))
        : r.start.typ === 'wohnung'
          ? 'Wohnung'
          : 'Firmensitz';
  if (erk.name) p.push({ key: 'name', label: 'Name der Reise', wert: erk.name, vorgewaehlt: !r.name.trim() });
  if (erk.anlass) p.push({ key: 'anlass', label: 'Anlass', wert: erk.anlass, vorgewaehlt: !r.anlass.trim() });
  if (erk.zielOrt) {
    const z = orte.get(erk.zielOrt);
    p.push({ key: 'ziel', label: 'Reiseziel', wert: [erk.zielBezeichnung, ortName(z)].filter(Boolean).join(', '), vorgewaehlt: !r.ziel.ort.trim() });
  }
  if (erk.start) p.push({ key: 'start', label: 'Startpunkt', wert: startText, vorgewaehlt: true });
  if (erk.hin.length) {
    p.push({
      key: 'hin',
      label: `Hinreise · ${zeit(erk.hinDatum, erk.hinZeit)}`,
      wert: erk.hin.map((s) => streckeText(s, orte, startText)).join('\n'),
      vorgewaehlt: !r.strecken.some((s) => s.richtung === 'hin'),
    });
  }
  if (erk.rueck.length || erk.rueckUmgekehrt) {
    p.push({
      key: 'rueck',
      label: `Rückreise · ${zeit(erk.rueckDatum, erk.rueckZeit)}`,
      wert: erk.rueck.length ? erk.rueck.map((s) => streckeText(s, orte, startText)).join('\n') : 'Hinreise in umgekehrter Reihenfolge',
      vorgewaehlt: !r.strecken.some((s) => s.richtung === 'rueck'),
    });
  }
  if (erk.hotel) {
    const h = erk.hotel;
    const n = h.naechte ?? (erk.hinDatum && erk.rueckDatum ? Math.round((Date.parse(erk.rueckDatum) - Date.parse(erk.hinDatum)) / 86400000) : undefined);
    p.push({
      key: 'hotel',
      label: 'Übernachtung',
      wert: [h.name ?? 'Unterkunft', n ? `${n} ${n === 1 ? 'Nacht' : 'Nächte'}` : '', h.fruehstueck ? 'mit Frühstück' : '', h.preisCent ? fmtEUR(h.preisCent) : ''].filter(Boolean).join(', '),
      vorgewaehlt: !r.uebernachtungen.length,
    });
  }
  if (erk.kosten.length) p.push({ key: 'kosten', label: 'Weitere Kosten', wert: erk.kosten.map((k) => `${k.beschreibung} ${fmtEUR(k.betragCent)}`).join('\n'), vorgewaehlt: true });
  if (erk.kostenstelle) p.push({ key: 'kostenstelle', label: 'Kostenstelle/Projekt', wert: erk.kostenstelle, vorgewaehlt: !r.kostenstelle });
  return p;
}

function datumZeit(d?: string, z?: string): string {
  return d ? (z ? `${d}T${z}` : d) : '';
}

export function wendeAn(r0: Reise, erk: Erkannt, orte: Map<string, Ort>, auswahl: Set<PunktKey>, e: Einstellungen): Reise {
  const r = clone(r0);
  const an = (k: PunktKey) => auswahl.has(k);
  if (an('name') && erk.name) r.name = erk.name;
  if (an('anlass') && erk.anlass) r.anlass = erk.anlass;
  if (an('kostenstelle') && erk.kostenstelle) r.kostenstelle = erk.kostenstelle;
  if (an('ziel') && erk.zielOrt) {
    const z = orte.get(erk.zielOrt) ?? { ort: erk.zielOrt, land: erk.zielLand ?? 'DE' };
    r.ziel = { bezeichnung: erk.zielBezeichnung ?? z.bezeichnung ?? r.ziel.bezeichnung, strasse: z.strasse ?? '', plz: z.plz ?? '', ort: z.ort, land: z.land || 'DE' };
  }
  if (an('start') && erk.start) {
    if (erk.start.typ !== 'ort') r.start = { typ: erk.start.typ };
    else if (erk.start.ort) {
      const o = orte.get(erk.start.ort) ?? { ort: erk.start.ort, land: 'DE' };
      const gleich = (x: string) => !!x && normalize(x) === normalize(o.ort);
      if (gleich(e.firma.ort)) r.start = { typ: 'firmensitz' };
      else if (gleich(e.wohnung.ort)) r.start = { typ: 'wohnung' };
      else r.start = { typ: 'abweichend', ort: { ...o, bezeichnung: undefined } };
    }
  }

  const start = startOrt(r, e);
  const ortFuer = (name: string | undefined, fallback: Ort): Ort => {
    if (!name) return vollOrt(fallback);
    if (name === '__start__') return vollOrt(start);
    if (erk.zielOrt && normalize(name) === normalize(erk.zielOrt) && r.ziel.ort) return vollOrt(r.ziel);
    if (normalize(name) === normalize(start.ort)) return vollOrt(start);
    const o = orte.get(name) ?? { ort: name, land: landFuerOrt(name) ?? 'DE' };
    return vollOrt(o);
  };
  const baue = (liste: ErkannteStrecke[], richtung: 'hin' | 'rueck', datum?: string, uhr?: string, erstesVon?: Ort): Teilstrecke[] => {
    let vorher = erstesVon ?? start;
    return liste.map((s, i) => {
      const vm = s.vm ?? 'pkw';
      const info = VERKEHRSMITTEL[vm];
      let kostenart = info.kostenart;
      if (s.preisCent && !(info.km && s.km)) kostenart = 'beleg';
      const von = i === 0 ? ortFuer(s.von, vorher) : vorher;
      const nach = ortFuer(s.nach, r.ziel);
      vorher = nach;
      return {
        id: uid(),
        richtung,
        von,
        nach,
        verkehrsmittel: vm,
        abfahrt: i === 0 ? datumZeit(datum, uhr) : datumZeit(datum),
        ankunft: '',
        kostenart,
        km: kostenart === 'km' ? s.km : undefined,
        betraege: kostenart === 'beleg' ? [{ ust: info.ust === '0' && info.km ? '19' : info.ust, bruttoCent: s.preisCent ?? 0 }] : [],
        bezahlt: 'privat',
        belege: [],
      };
    });
  };

  if (an('hin') && erk.hin.length) r.strecken = [...r.strecken, ...baue(erk.hin, 'hin', erk.hinDatum, erk.hinZeit)];
  if (an('rueck') && (erk.rueck.length || erk.rueckUmgekehrt)) {
    const letzteHin = [...r.strecken].filter((s) => s.richtung === 'hin').sort(nachAbfahrt).pop();
    let rueck: Teilstrecke[];
    if (erk.rueck.length) rueck = baue(erk.rueck, 'rueck', erk.rueckDatum, erk.rueckZeit, letzteHin?.nach ?? r.ziel);
    else {
      rueck = rueckreise(r).map((s, i) => ({ ...s, abfahrt: i === 0 ? datumZeit(erk.rueckDatum, erk.rueckZeit) : datumZeit(erk.rueckDatum) }));
      if (!rueck.length && r.ziel.ort) rueck = baue([{ nach: '__start__', vm: erk.hin[0]?.vm }], 'rueck', erk.rueckDatum, erk.rueckZeit, vollOrt(r.ziel));
    }
    r.strecken = [...r.strecken, ...rueck];
  }

  if (an('hotel') && erk.hotel) {
    const h = erk.hotel;
    const anreise = erk.hinDatum ?? '';
    const abreise = erk.rueckDatum && erk.rueckDatum > anreise ? erk.rueckDatum : anreise && h.naechte ? addDays(anreise, h.naechte) : anreise ? addDays(anreise, 1) : '';
    const land = r.ziel.land || 'DE';
    const u: Uebernachtung = {
      id: uid(),
      bezeichnung: h.name ?? '',
      ort: { ort: r.ziel.ort, land, plz: r.ziel.plz },
      anreise,
      abreise,
      betraege: [{ ust: land === 'DE' ? '7' : 'ausl', bruttoCent: h.preisCent ?? 0 }],
      fruehstueck: h.fruehstueck ? 'inklusive' : 'nein',
      bezahlt: 'privat',
      belege: [],
    };
    r.uebernachtungen = [...r.uebernachtungen, u];
  }

  if (an('kosten')) {
    const neu: Kosten[] = erk.kosten.map((k) => ({
      id: uid(),
      kategorie: k.seminar ? 'seminar' : 'sonstige',
      beschreibung: k.beschreibung,
      datum: erk.hinDatum ?? today(),
      betraege: [{ ust: '19', bruttoCent: k.betragCent }],
      bezahlt: 'privat',
      belege: [],
    }));
    r.kosten = [...r.kosten, ...neu];
  }
  return r;
}
