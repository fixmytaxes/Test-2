// Geschätzte Steuerersparnis einer Reise – als Anreiz beim Erfassen, keine Steuerberechnung.
//
// Grundlage sind die abziehbaren Betriebsausgaben:
//   Reisekosten netto (bei Vorsteuerabzug ohne USt, sonst brutto) nach Kürzungen/Erstattungen
//   + Bewirtungskosten zu 70 % (§ 4 Abs. 5 Satz 1 Nr. 2 EStG)
// multipliziert mit dem pauschalen Steuersatz der Rechtsform:
//   Kapitalgesellschaft ≈ 30 % (Körperschaftsteuer 15 % + Solidaritätszuschlag + Gewerbesteuer)
//   Einzelunternehmen/Personengesellschaft 42 % (Einkommensteuer-Spitzensatz)
// Die erstattungsfähige Vorsteuer wird gesondert ausgewiesen.
import type { Rechtsform, SteuerEinstellung } from '../types';
import type { Abrechnung } from './totals';

export const RECHTSFORMEN: Record<Rechtsform, { label: string; kurz: string; satz: number; erklaerung: string }> = {
  kapital: {
    label: 'Kapitalgesellschaft (GmbH, UG, AG)',
    kurz: 'Kapitalgesellschaft',
    satz: 30,
    erklaerung: 'Körperschaftsteuer 15 % zzgl. Solidaritätszuschlag und Gewerbesteuer – zusammen rund 30 %.',
  },
  personen: {
    label: 'Einzelunternehmen / Personengesellschaft',
    kurz: 'Einzelunternehmen/Personengesellschaft',
    satz: 42,
    erklaerung: 'Einkommensteuer-Spitzensatz 42 % (ohne Solidaritätszuschlag und Kirchensteuer).',
  },
};

export interface Ersparnis {
  /** abziehbare Kosten als Bemessungsgrundlage */
  basisCent: number;
  satz: number;
  /** geschätzte Ertragsteuerersparnis */
  steuerCent: number;
  /** erstattungsfähige Vorsteuer */
  vorsteuerCent: number;
  gesamtCent: number;
}

/** null, solange keine Rechtsform gewählt oder die Anzeige abgeschaltet ist */
export function steuerersparnis(a: Abrechnung, s: SteuerEinstellung | undefined): Ersparnis | null {
  if (!s?.rechtsform || !s.anzeigen) return null;
  const sm = a.summen;
  const basis = s.vorsteuerabzug ? sm.nettoReise + sm.bewirtung.abziehbarCent : sm.reisekostenNachKorrektur + Math.round(sm.bewirtung.bruttoCent * 0.7);
  const steuerCent = Math.round((Math.max(0, basis) * (s.satz || 0)) / 100);
  const vorsteuerCent = s.vorsteuerabzug ? Math.max(0, sm.vorsteuerReise + sm.bewirtung.vorsteuerCent) : 0;
  return { basisCent: Math.max(0, basis), satz: s.satz, steuerCent, vorsteuerCent, gesamtCent: steuerCent + vorsteuerCent };
}
