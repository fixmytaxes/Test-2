import { describe, expect, it } from 'vitest';
import { steuerersparnis } from '../src/lib/steuer';
import { berechne } from '../src/lib/totals';
import { beispielReise, E } from './helpers';

const a = berechne(beispielReise(), E());

describe('Geschätzte Steuerersparnis', () => {
  it('ohne gewählte Rechtsform keine Schätzung', () => {
    expect(steuerersparnis(a, { satz: 30, vorsteuerabzug: true, anzeigen: true })).toBeNull();
  });

  it('Kapitalgesellschaft 30 % auf abziehbare Nettokosten, Bewirtung zu 70 %', () => {
    // Reisekosten netto 1.532,42 € (1.634,60 € brutto − 102,18 € Vorsteuer) + Bewirtung 70 % von 91,40 € = 63,98 €
    const r = steuerersparnis(a, { rechtsform: 'kapital', satz: 30, vorsteuerabzug: true, anzeigen: true })!;
    expect(r.basisCent).toBe(153242 + 6398);
    expect(r.steuerCent).toBe(47892);
    expect(r.vorsteuerCent).toBe(10218);
    expect(r.gesamtCent).toBe(47892 + 10218);
  });

  it('Einzelunternehmen/Personengesellschaft 42 %', () => {
    const r = steuerersparnis(a, { rechtsform: 'personen', satz: 42, vorsteuerabzug: true, anzeigen: true })!;
    expect(r.steuerCent).toBe(Math.round(159640 * 0.42));
  });

  it('ohne Vorsteuerabzug zählen die Bruttobeträge', () => {
    const r = steuerersparnis(a, { rechtsform: 'kapital', satz: 30, vorsteuerabzug: false, anzeigen: true })!;
    expect(r.basisCent).toBe(163460 + 6398);
    expect(r.vorsteuerCent).toBe(0);
  });

  it('Anzeige abgeschaltet', () => {
    expect(steuerersparnis(a, { rechtsform: 'kapital', satz: 30, vorsteuerabzug: true, anzeigen: false })).toBeNull();
  });
});
