import { describe, expect, it } from 'vitest';
import { analysiere } from '../src/lib/sprache';

const HEUTE = '2026-12-02'; // Mittwoch

describe('Spracheingabe auswerten', () => {
  it('Beispiel mit drei Teilstrecken, Hotel und Rückreise', () => {
    const e = analysiere(
      'Am 9. November fahre ich um 6 Uhr mit dem Auto von Wiesbaden nach Frankfurt, fliege dann nach Wien und fahre mit dem Mietwagen weiter nach Innsbruck zum Steuerfachkongress. Ich übernachte zwei Nächte im Hotel am Congress mit Frühstück. Rückreise am 11. November um 8 Uhr.',
      HEUTE,
    );
    expect(e.hinDatum).toBe('2026-11-09');
    expect(e.hinZeit).toBe('06:00');
    expect(e.hin.map((s) => [s.vm, s.von, s.nach])).toEqual([
      ['pkw', 'Wiesbaden', 'Frankfurt'],
      ['flug', 'Frankfurt', 'Wien'],
      ['mietwagen', 'Wien', 'Innsbruck'],
    ]);
    expect(e.zielOrt).toBe('Innsbruck');
    expect(e.zielLand).toBe('AT');
    expect(e.anlass).toBe('Steuerfachkongress');
    expect(e.name).toBe('Steuerfachkongress Innsbruck');
    expect(e.start).toEqual({ typ: 'ort', ort: 'Wiesbaden' });
    expect(e.hotel).toMatchObject({ name: 'Hotel am Congress', naechte: 2, fruehstueck: true });
    expect(e.rueckDatum).toBe('2026-11-11');
    expect(e.rueckZeit).toBe('08:00');
    expect(e.rueckUmgekehrt).toBe(true);
  });

  it('Tagesreise mit relativem Datum, Zug und Kunde', () => {
    const e = analysiere('Morgen Kundentermin bei der Müller GmbH in Köln, Abfahrt 7:30 mit dem Zug, zurück am selben Tag.', HEUTE);
    expect(e.hinDatum).toBe('2026-12-03');
    expect(e.hinZeit).toBe('07:30');
    expect(e.zielOrt).toBe('Köln');
    expect(e.hin).toEqual([expect.objectContaining({ nach: 'Köln', vm: 'bahn' })]);
    expect(e.anlass).toMatch(/^Kundentermin bei der Müller GmbH/);
    expect(e.zielBezeichnung).toBe('Müller GmbH');
    expect(e.rueckDatum).toBe('2026-12-03');
    expect(e.rueckUmgekehrt).toBe(true);
  });

  it('Datumsspanne, Messe im Ausland, Flug ab Frankfurt', () => {
    const e = analysiere('Vom 3. bis 5. März Messe in Paris, Flug ab Frankfurt für 240 Euro.', HEUTE);
    expect(e.hinDatum).toBe('2027-03-03');
    expect(e.rueckDatum).toBe('2027-03-05');
    expect(e.zielOrt).toBe('Paris');
    expect(e.zielLand).toBe('FR');
    expect(e.anlass).toBe('Messe');
    expect(e.hin[0]).toMatchObject({ von: 'Frankfurt', nach: 'Paris', vm: 'flug', preisCent: 24000 });
  });

  it('Wochentag, Kilometer, Seminargebühr, abends zurück', () => {
    const e = analysiere('Nächsten Dienstag fahre ich mit meinem Auto 120 Kilometer nach Stuttgart zu einer Schulung, Seminargebühr 450 Euro, abends zurück.', HEUTE);
    expect(e.hinDatum).toBe('2026-12-08');
    expect(e.rueckDatum).toBe('2026-12-08');
    expect(e.hin[0]).toMatchObject({ nach: 'Stuttgart', vm: 'pkw', km: 120 });
    expect(e.anlass).toBe('Schulung');
    expect(e.kosten).toEqual([{ beschreibung: 'Seminargebühr', betragCent: 45000, seminar: true }]);
  });

  it('klein getippt, Datum ohne Jahr am Jahreswechsel', () => {
    const e = analysiere('fahrt nach hamburg zur messe am 12.01.', HEUTE);
    expect(e.zielOrt).toBe('Hamburg');
    expect(e.anlass).toBe('Messe');
    expect(e.hinDatum).toBe('2027-01-12');
  });

  it('Start von zu Hause und explizite Rückreise mit eigener Route', () => {
    const e = analysiere('Am 14.10. starte ich von zu Hause mit dem Zug nach Berlin zur Besprechung mit dem Mandanten. Rückflug am 15.10. von Berlin nach Frankfurt um 18:15.', HEUTE);
    expect(e.start).toEqual({ typ: 'wohnung' });
    expect(e.hin[0]).toMatchObject({ nach: 'Berlin', vm: 'bahn' });
    expect(e.rueck[0]).toMatchObject({ von: 'Berlin', nach: 'Frankfurt', vm: 'flug' });
    expect(e.rueckUmgekehrt).toBe(false);
    expect(e.rueckZeit).toBe('18:15');
    expect(e.anlass).toBe('Besprechung mit dem Mandanten');
  });
});
