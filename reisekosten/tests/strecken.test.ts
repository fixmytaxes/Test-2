import { describe, expect, it } from 'vitest';
import { neueStrecke, streckenAbgleichen } from '../src/lib/strecken';
import { analysiere } from '../src/lib/sprache';
import { wendeAn, vorschau, type PunktKey } from '../src/lib/spracheAnwenden';
import type { Ort } from '../src/types';
import { E, reise } from './helpers';

const e = E();
const ziel: Ort = { bezeichnung: 'Congress Innsbruck', strasse: 'Rennweg 3', plz: '6020', ort: 'Innsbruck', land: 'AT' };

describe('Vorbelegung der Teilstrecken', () => {
  it('erste Strecke übernimmt Firmensitz und Reiseziel mit vollständiger Anschrift', () => {
    const r = reise({ ziel });
    const s = neueStrecke(r, e);
    expect(s.von).toEqual({ bezeichnung: 'Muster GmbH', strasse: 'Hauptstr. 1', plz: '65183', ort: 'Wiesbaden', land: 'DE' });
    expect(s.nach).toEqual(ziel);
  });

  it('weitere Strecke beginnt am vorherigen Ziel und führt weiter zum Reiseziel', () => {
    const r = reise({ ziel });
    const s1 = { ...neueStrecke(r, e), nach: { ort: 'Frankfurt am Main', land: 'DE' }, abfahrt: '2026-11-09T06:00', ankunft: '2026-11-09T06:45' };
    const s2 = neueStrecke({ ...r, strecken: [s1] }, e);
    expect(s2.von).toMatchObject({ ort: 'Frankfurt am Main' });
    expect(s2.nach).toEqual(ziel);
    expect(s2.abfahrt).toBe('2026-11-09T06:45');
  });

  it('Rückreise-Strecke führt zum Startpunkt zurück', () => {
    const r = reise({ ziel });
    const hin = { ...neueStrecke(r, e), abfahrt: '2026-11-09T06:00', ankunft: '2026-11-09T12:00' };
    const rueck = neueStrecke({ ...r, strecken: [hin] }, e, 'rueck');
    expect(rueck.von).toEqual(ziel);
    expect(rueck.nach).toMatchObject({ ort: 'Wiesbaden', plz: '65183' });
  });

  it('Änderung des Reiseziels zieht unveränderte Strecken mit, geänderte nicht', () => {
    const alt = reise({ ziel: { ort: 'Innsbruck', land: 'AT' } });
    const s1 = neueStrecke(alt, e);
    const s2 = { ...neueStrecke(alt, e), nach: { ort: 'Wien', land: 'AT' } };
    const vorher = { ...alt, strecken: [s1, s2] };
    const neu = streckenAbgleichen(vorher, { ...vorher, ziel }, e);
    expect(neu.strecken[0].nach).toEqual(ziel);
    expect(neu.strecken[1].nach).toEqual({ ort: 'Wien', land: 'AT' });
  });

  it('erste Strecke ohne Ziel wird beim späteren Eintragen des Ziels befüllt', () => {
    const leer = reise({ ziel: { ort: '', land: 'DE' } });
    const s = neueStrecke(leer, e);
    const vorher = { ...leer, strecken: [s] };
    const neu = streckenAbgleichen(vorher, { ...vorher, ziel }, e);
    expect(neu.strecken[0].nach).toEqual(ziel);
  });
});

describe('Spracheingabe übernehmen', () => {
  it('legt Reisedaten, Hin- und Rückreise und Hotel an', () => {
    const text = 'Am 9. November fahre ich um 6 Uhr mit dem Auto von Wiesbaden nach Frankfurt, fliege dann nach Wien und fahre mit dem Mietwagen weiter nach Innsbruck zum Steuerfachkongress. Ich übernachte zwei Nächte im Hotel am Congress mit Frühstück. Rückreise am 11. November um 8 Uhr.';
    const erk = analysiere(text, '2026-12-02');
    const orte = new Map<string, Ort>([
      ['Wiesbaden', { ort: 'Wiesbaden', land: 'DE' }],
      ['Frankfurt', { ort: 'Frankfurt am Main', land: 'DE' }],
      ['Wien', { ort: 'Wien', land: 'AT' }],
      ['Innsbruck', { ort: 'Innsbruck', land: 'AT' }],
    ]);
    const leer = reise({ name: '', anlass: '', ziel: { ort: '', land: 'DE' } });
    const punkte = vorschau(erk, leer, orte);
    const alle = new Set<PunktKey>(punkte.filter((p) => p.vorgewaehlt).map((p) => p.key));
    expect([...alle].sort()).toEqual(['anlass', 'hin', 'hotel', 'name', 'rueck', 'start', 'ziel'].sort());
    const r = wendeAn(leer, erk, orte, alle, e);
    expect(r.name).toBe('Steuerfachkongress Innsbruck');
    expect(r.ziel).toMatchObject({ ort: 'Innsbruck', land: 'AT' });
    expect(r.start).toEqual({ typ: 'firmensitz' });
    const hin = r.strecken.filter((s) => s.richtung === 'hin');
    expect(hin.map((s) => [s.verkehrsmittel, s.von.ort, s.nach.ort])).toEqual([
      ['pkw', 'Wiesbaden', 'Frankfurt am Main'],
      ['flug', 'Frankfurt am Main', 'Wien'],
      ['mietwagen', 'Wien', 'Innsbruck'],
    ]);
    expect(hin[0].von).toMatchObject({ strasse: 'Hauptstr. 1', plz: '65183' });
    expect(hin[0].abfahrt).toBe('2026-11-09T06:00');
    expect(hin[1].abfahrt).toBe('2026-11-09');
    const rueck = r.strecken.filter((s) => s.richtung === 'rueck');
    expect(rueck.map((s) => s.nach.ort)).toEqual(['Wien', 'Frankfurt am Main', 'Wiesbaden']);
    expect(rueck[0].abfahrt).toBe('2026-11-11T08:00');
    expect(r.uebernachtungen[0]).toMatchObject({ bezeichnung: 'Hotel am Congress', anreise: '2026-11-09', abreise: '2026-11-11', fruehstueck: 'inklusive' });
  });
});
