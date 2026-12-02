// Wertet eine frei gesprochene (oder getippte) Reisebeschreibung aus und erkennt die wichtigsten Angaben:
// Anlass, Reiseziel, Startpunkt, Datum/Uhrzeit von Hin- und Rückreise, Teilstrecken mit Verkehrsmitteln,
// Kilometer, Preise, Übernachtung und Gebühren. Läuft vollständig lokal (regelbasiert, ohne Cloud-Dienst).
import type { Verkehrsmittel } from '../types';
import { countryOptions } from '../data/countries';
import { addDays, pad } from './dates';
import { normalize } from './util';

export interface ErkannteStrecke {
  von?: string;
  nach: string;
  vm?: Verkehrsmittel;
  km?: number;
  preisCent?: number;
}

export interface Erkannt {
  name?: string;
  anlass?: string;
  zielOrt?: string;
  zielLand?: string;
  zielBezeichnung?: string;
  /** 'firmensitz' | 'wohnung' – oder ein genannter Ort */
  start?: { typ: 'firmensitz' | 'wohnung' | 'ort'; ort?: string };
  hinDatum?: string;
  hinZeit?: string;
  rueckDatum?: string;
  rueckZeit?: string;
  hin: ErkannteStrecke[];
  rueck: ErkannteStrecke[];
  /** Rückreise erwähnt, aber ohne eigene Route → Hinreise umkehren */
  rueckUmgekehrt: boolean;
  hotel?: { name?: string; naechte?: number; fruehstueck?: boolean; preisCent?: number };
  kosten: { beschreibung: string; betragCent: number; seminar: boolean }[];
  kostenstelle?: string;
}

const MONATE: Record<string, number> = {
  januar: 1, jan: 1, jaenner: 1, februar: 2, feb: 2, maerz: 3, marz: 3, mar: 3, april: 4, apr: 4, mai: 5, juni: 6, jun: 6, juli: 7, jul: 7,
  august: 8, aug: 8, september: 9, sep: 9, sept: 9, oktober: 10, okt: 10, november: 11, nov: 11, dezember: 12, dez: 12,
};
const MONAT_RE = '(januar|jänner|jan|februar|feb|märz|maerz|mär|april|apr|mai|juni|jun|juli|jul|august|aug|september|sept|sep|oktober|okt|november|nov|dezember|dez)\\.?';

const ZAHLWORT: Record<string, number> = {
  ein: 1, eine: 1, einer: 1, einen: 1, eins: 1, zwei: 2, drei: 3, vier: 4, fünf: 5, fuenf: 5, sechs: 6, sieben: 7, acht: 8, neun: 9, zehn: 10, elf: 11, zwölf: 12, zwoelf: 12,
};

const ORDINAL: Record<string, number> = (() => {
  const basis = ['ers', 'zwei', 'drit', 'vier', 'fünf', 'sechs', 'sieb', 'ach', 'neun', 'zehn', 'elf', 'zwölf', 'dreizehn', 'vierzehn', 'fünfzehn', 'sechzehn', 'siebzehn', 'achtzehn', 'neunzehn'];
  const m: Record<string, number> = {};
  basis.forEach((b, i) => (m[b + 'ten'] = i + 1));
  m['ersten'] = 1;
  m['dritten'] = 3;
  m['siebten'] = 7;
  m['achten'] = 8;
  const zehner: [string, number][] = [['zwanzigsten', 20], ['dreißigsten', 30]];
  for (const [z, n] of zehner) m[z] = n;
  ['ein', 'zwei', 'drei', 'vier', 'fünf', 'sechs', 'sieben', 'acht', 'neun'].forEach((e, i) => (m[`${e}undzwanzigsten`] = 21 + i));
  m['einunddreißigsten'] = 31;
  return m;
})();

const WOCHENTAGE = ['sonntag', 'montag', 'dienstag', 'mittwoch', 'donnerstag', 'freitag', 'samstag'];

// Verkehrsmittel – Reihenfolge wichtig: spezifische Begriffe zuerst
const VM_MUSTER: [Verkehrsmittel, RegExp][] = [
  ['mietwagen', /\b(miet|leih)(wagen|auto|fahrzeug)\w*|\bsixt\b|\beuropcar\b|\bhertz\b|\bavis\b/i],
  ['firmenwagen', /\b(firmen|dienst|geschäfts)(wagen|auto|fahrzeug)\w*/i],
  ['fahrgemeinschaft', /\bfahrgemeinschaft|\bmitfahr\w*|\bnimmt mich mit|\bfahre (bei \w+ )?mit\b(?! dem| der| meinem| meiner| einem| einer)/i],
  ['taxi', /\btaxi\w*|\buber\b/i],
  ['flug', /(?<!aus)flug\w*|\bflieg\w*|\bflog\b|\bflieger\b/i],
  ['oepnv', /\b(s-bahn|u-bahn|straßenbahn|strassenbahn|tram|bus|busse|öpnv|nahverkehr|regionalbahn|regionalexpress|rb\b|re\b)/i],
  ['bahn', /\b(zug|züge|zuges|bahn|ice|ic|ec|intercity|db|fernverkehr|bahnfahrt)\b/i],
  ['motorrad', /\b(motorrad|roller|moped)\w*/i],
  ['fahrrad', /\b(fahrrad|e-bike|ebike|rad)\b/i],
  ['pkw', /\b(auto|pkw|wagen|privatwagen|eigenen? (?:wagen|auto|pkw))\b|\bfahre\b(?=.*\bkm\b|.*kilometer)/i],
];

const ANLASS_WORT =
  /(kongress|tagung|messe|seminar|schulung|fortbildung|weiterbildung|workshop|konferenz|termin|besprechung|meeting|mandant|kunde|kundin|präsentation|vortrag|sitzung|verhandlung|besuch|prüfung|audit|veranstaltung|event|symposium|forum|gespräch|beratung|inventur|baustelle|montage|akquise|treffen|lehrgang|kurs|jahrestagung|fachtagung|versammlung|vorstellung|abnahme|wartung|schulungstag|teilnahme|kick-?off|review)/i;

const STOPP_WOERTER = new Set(
  [
    'hause', 'zuhause', 'dort', 'der', 'die', 'das', 'dem', 'den', 'des', 'ein', 'eine', 'einem', 'einen', 'einer', 'mein', 'meine', 'meinem', 'meinen',
    'ich', 'wir', 'uhr', 'und', 'dann', 'am', 'um', 'zum', 'zur', 'mit', 'von', 'nach', 'heute', 'morgen', 'abend', 'abends', 'früh', 'mittag', 'mittags',
    'rückreise', 'rückfahrt', 'rückflug', 'zurück', 'hotel', 'übernachtung', 'kunden', 'kunde', 'flughafen', 'bahnhof',
    ...WOCHENTAGE,
    ...Object.keys(MONATE),
    'märz', 'jänner',
  ].map((w) => w.toLowerCase()),
);
const VERBINDER = new Set(['am', 'an', 'der', 'im', 'in', 'bei', 'ob', 'auf', 'vor', 'de', 'la', 'le', 'sur', 'upon', 'del']);

/** Liest einen Ortsnamen ab einer Position: erstes Wort (beliebige Schreibung), dann Großgeschriebenes bzw. Verbinder */
function leseOrt(text: string, ab: number): string | undefined {
  const rest = text.slice(ab);
  const woerter = rest.split(/\s+/).filter(Boolean);
  const out: string[] = [];
  for (let i = 0; i < woerter.length && out.length < 5; i++) {
    const roh = woerter[i];
    const w = roh.replace(/[.,;:!?()"„“]+$/g, '');
    const lw = w.toLowerCase();
    if (!w) break;
    if (i === 0) {
      if (STOPP_WOERTER.has(lw) || /^\d/.test(w)) return undefined;
      out.push(w.charAt(0).toUpperCase() + w.slice(1));
    } else if (/^[A-ZÄÖÜ]/.test(w) && !STOPP_WOERTER.has(lw) && !/^(Ich|Wir|Dort|Dann|Rückreise|Hotel)$/.test(w)) {
      out.push(w);
    } else if (VERBINDER.has(lw) && woerter[i + 1] && /^[A-ZÄÖÜ]/.test(woerter[i + 1]) && !STOPP_WOERTER.has(woerter[i + 1].toLowerCase().replace(/[.,;:!?]+$/, ''))) {
      out.push(w);
    } else break;
    if (/[.,;:!?]$/.test(roh)) break;
  }
  const ort = out.join(' ').trim();
  return ort || undefined;
}

function jahrFuer(tag: number, monat: number, heute: string, jahr?: number): string {
  const [hy, hm, hd] = heute.split('-').map(Number);
  let y = jahr ?? hy;
  if (y < 100) y += 2000;
  if (jahr === undefined) {
    // Nächstgelegenes Datum: mehr als 6 Monate in der Zukunft → Vorjahr, mehr als 6 Monate zurück → nächstes Jahr
    const diff = (monat - hm) * 31 + (tag - hd);
    if (diff > 183) y -= 1;
    else if (diff < -183) y += 1;
  }
  return `${y}-${pad(monat)}-${pad(tag)}`;
}

interface Fund {
  pos: number;
  ende: number;
  wert: string;
}

function findeDaten(text: string, heute: string): { daten: Fund[]; spanne?: [Fund, Fund] } {
  const daten: Fund[] = [];
  const t = text;
  let spanne: [Fund, Fund] | undefined;
  // "vom 9. bis (zum) 11. November" / "9. bis 11.11."
  const rs = new RegExp(`\\b(?:vom\\s+)?(\\d{1,2})\\.?\\s*(?:bis|-|–)\\s*(?:zum\\s+)?(\\d{1,2})\\.\\s*(?:${MONAT_RE}|(\\d{1,2})\\.)(?:\\s*(\\d{4}))?`, 'i');
  const mr = rs.exec(t);
  if (mr) {
    const monat = mr[3] ? MONATE[normalize(mr[3]).replace(/\./g, '')] : Number(mr[4]);
    if (monat >= 1 && monat <= 12) {
      const j = mr[5] ? Number(mr[5]) : undefined;
      const a = { pos: mr.index, ende: mr.index + mr[0].length, wert: jahrFuer(Number(mr[1]), monat, heute, j) };
      const b = { pos: mr.index, ende: mr.index + mr[0].length, wert: jahrFuer(Number(mr[2]), monat, heute, j) };
      spanne = [a, b];
      daten.push(a, b);
    }
  }
  const belegt = (pos: number) => daten.some((d) => pos >= d.pos && pos < d.ende);
  // 9. November (2026)
  const rm = new RegExp(`\\b(\\d{1,2})\\.?\\s+${MONAT_RE}(?:\\s+(\\d{4}))?`, 'gi');
  for (const m of t.matchAll(rm)) {
    if (belegt(m.index!)) continue;
    const monat = MONATE[normalize(m[2]).replace(/\./g, '')];
    if (monat) daten.push({ pos: m.index!, ende: m.index! + m[0].length, wert: jahrFuer(Number(m[1]), monat, heute, m[3] ? Number(m[3]) : undefined) });
  }
  // neunten November
  const ro = new RegExp(`\\b(${Object.keys(ORDINAL).join('|')})\\s+${MONAT_RE}`, 'gi');
  for (const m of t.matchAll(ro)) {
    if (belegt(m.index!)) continue;
    const monat = MONATE[normalize(m[2]).replace(/\./g, '')];
    const tag = ORDINAL[m[1].toLowerCase()];
    if (monat && tag) daten.push({ pos: m.index!, ende: m.index! + m[0].length, wert: jahrFuer(tag, monat, heute) });
  }
  // 09.11.(2026)
  for (const m of t.matchAll(/\b(\d{1,2})\.(\d{1,2})\.(\d{2,4})?(?!\d)/g)) {
    if (belegt(m.index!)) continue;
    const tag = Number(m[1]);
    const monat = Number(m[2]);
    if (tag >= 1 && tag <= 31 && monat >= 1 && monat <= 12) daten.push({ pos: m.index!, ende: m.index! + m[0].length, wert: jahrFuer(tag, monat, heute, m[3] ? Number(m[3]) : undefined) });
  }
  // heute, morgen, übermorgen, gestern, vorgestern
  const rel: [RegExp, number][] = [
    [/\bübermorgen\b/gi, 2],
    [/\bvorgestern\b/gi, -2],
    [/\bmorgen\b(?!s)/gi, 1],
    [/\bheute\b/gi, 0],
    [/\bgestern\b/gi, -1],
  ];
  for (const [re, d] of rel) {
    for (const m of t.matchAll(re)) {
      if (belegt(m.index!)) continue;
      // "morgen früh" ist relativ, "am Morgen" nicht
      if (d === 1 && /\b(am|den|jeden)\s+$/i.test(t.slice(0, m.index!))) continue;
      daten.push({ pos: m.index!, ende: m.index! + m[0].length, wert: addDays(heute, d) });
    }
  }
  // (am|nächsten|kommenden|letzten) Montag
  const wd = new RegExp(`\\b(nächste[nrs]?|kommende[nrs]?|letzte[nrs]?|vergangene[nrs]?|diese[nrs]?)?\\s*(?:woche\\s+)?(${WOCHENTAGE.join('|')})\\b`, 'gi');
  for (const m of t.matchAll(wd)) {
    if (belegt(m.index!)) continue;
    const ziel = WOCHENTAGE.indexOf(m[2].toLowerCase());
    const heuteWt = new Date(heute + 'T12:00:00Z').getUTCDay();
    const vor = /^(letzte|vergangene)/i.test(m[1] ?? '');
    let diff = (ziel - heuteWt + 7) % 7;
    if (vor) diff = diff === 0 ? -7 : diff - 7;
    else if (diff === 0) diff = 7;
    daten.push({ pos: m.index!, ende: m.index! + m[0].length, wert: addDays(heute, diff) });
  }
  daten.sort((a, b) => a.pos - b.pos);
  return { daten, spanne };
}

function findeZeiten(text: string): Fund[] {
  const out: Fund[] = [];
  const re = /\b(?:(?:um|ab|gegen|abfahrt|abflug|los)\s+)?(\d{1,2})(?:[:.](\d{2}))?\s*uhr(?:\s+(\d{1,2})\b)?|\b(?:um|ab|gegen|abfahrt|abflug|start)\s+(\d{1,2})[:.](\d{2})\b|\b(\d{1,2}):(\d{2})\b/gi;
  for (const m of text.matchAll(re)) {
    const h = Number(m[1] ?? m[4] ?? m[6]);
    const min = Number(m[2] ?? m[3] ?? m[5] ?? m[7] ?? 0);
    if (h >= 0 && h <= 23 && min >= 0 && min <= 59) out.push({ pos: m.index!, ende: m.index! + m[0].length, wert: `${pad(h)}:${pad(min)}` });
  }
  // halb acht → 7:30
  const halb: Record<string, number> = { eins: 1, zwei: 2, drei: 3, vier: 4, fünf: 5, sechs: 6, sieben: 7, acht: 8, neun: 9, zehn: 10, elf: 11, zwölf: 12 };
  for (const m of text.matchAll(/\bhalb\s+(eins|zwei|drei|vier|fünf|sechs|sieben|acht|neun|zehn|elf|zwölf)\b/gi)) {
    out.push({ pos: m.index!, ende: m.index! + m[0].length, wert: `${pad(halb[m[1].toLowerCase()] - 1)}:30` });
  }
  return out.sort((a, b) => a.pos - b.pos);
}

function vmIn(text: string): Verkehrsmittel | undefined {
  for (const [vm, re] of VM_MUSTER) if (re.test(text)) return vm;
  return undefined;
}

function betragIn(text: string): number | undefined {
  const m = /(\d{1,3}(?:\.\d{3})*|\d+)(?:,(\d{1,2}))?\s*(?:€|euro|eur)\b/i.exec(text) ?? /(\d+)\.(\d{2})\s*(?:€|euro|eur)\b/i.exec(text);
  if (!m) return undefined;
  return Number(m[1].replace(/\./g, '')) * 100 + Number((m[2] ?? '0').padEnd(2, '0'));
}

function kmIn(text: string): number | undefined {
  const m = /(\d+(?:[.,]\d+)?)\s*(?:km|kilometer)\b/i.exec(text);
  return m ? Number(m[1].replace(',', '.')) : undefined;
}

/** Bekannte Städte im Ausland (Rückfall, wenn keine Adresssuche verfügbar ist) */
export const STAEDTE_LAND: Record<string, string> = {
  wien: 'AT', salzburg: 'AT', innsbruck: 'AT', graz: 'AT', linz: 'AT', klagenfurt: 'AT', bregenz: 'AT', villach: 'AT', 'st polten': 'AT',
  zurich: 'CH', basel: 'CH', bern: 'CH', genf: 'CH', luzern: 'CH', lausanne: 'CH', 'st gallen': 'CH', lugano: 'CH', winterthur: 'CH',
  paris: 'FR', lyon: 'FR', marseille: 'FR', strassburg: 'FR', strasbourg: 'FR', nizza: 'FR', toulouse: 'FR', lille: 'FR', bordeaux: 'FR', metz: 'FR',
  london: 'GB', manchester: 'GB', edinburgh: 'GB', birmingham: 'GB', dublin: 'IE',
  amsterdam: 'NL', rotterdam: 'NL', 'den haag': 'NL', utrecht: 'NL', eindhoven: 'NL', maastricht: 'NL', venlo: 'NL',
  brussel: 'BE', brussels: 'BE', antwerpen: 'BE', luttich: 'BE', gent: 'BE', luxemburg: 'LU',
  rom: 'IT', mailand: 'IT', venedig: 'IT', florenz: 'IT', bozen: 'IT', neapel: 'IT', turin: 'IT', verona: 'IT', bologna: 'IT',
  madrid: 'ES', barcelona: 'ES', valencia: 'ES', sevilla: 'ES', malaga: 'ES', palma: 'ES', 'palma de mallorca': 'ES',
  lissabon: 'PT', porto: 'PT', prag: 'CZ', brunn: 'CZ', pilsen: 'CZ', warschau: 'PL', krakau: 'PL', breslau: 'PL', posen: 'PL', danzig: 'PL', stettin: 'PL',
  budapest: 'HU', kopenhagen: 'DK', aarhus: 'DK', stockholm: 'SE', goteborg: 'SE', malmo: 'SE', oslo: 'NO', helsinki: 'FI',
  athen: 'GR', istanbul: 'TR', ankara: 'TR', dubai: 'AE', 'new york': 'US', boston: 'US', chicago: 'US', 'san francisco': 'US', 'los angeles': 'US',
  miami: 'US', washington: 'US', toronto: 'CA', peking: 'CN', shanghai: 'CN', tokio: 'JP', singapur: 'SG', bratislava: 'SK', ljubljana: 'SI', zagreb: 'HR',
};

export function landFuerOrt(ort: string): string | undefined {
  return STAEDTE_LAND[normalize(ort)];
}

function landImText(text: string): string | undefined {
  const n = ' ' + normalize(text) + ' ';
  const extra: Record<string, string> = { england: 'GB', grossbritannien: 'GB', usa: 'US', amerika: 'US', holland: 'NL', tschechien: 'CZ', 'die schweiz': 'CH' };
  for (const [w, c] of Object.entries(extra)) if (n.includes(` ${w} `)) return c;
  for (const o of countryOptions()) {
    if (o.code === 'DE') continue;
    const name = normalize(o.name);
    if (name.length > 3 && n.includes(` ${name} `)) return o.code;
  }
  return undefined;
}

function grossAnfang(s: string): string {
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function findeAnlass(text: string): { anlass?: string; bezeichnung?: string } {
  const exakt = /\b(?:anlass|grund|zweck)\s*(?:der reise\s*)?(?:ist|war|:)?\s+(?:die|der|das|ein|eine)?\s*([^.;,]+)/i.exec(text);
  if (exakt) return mitBezeichnung(exakt[1].trim());
  const muster = /\b(?:zum|zur|zu einem|zu einer|zu|für den|für die|für das|für einen|für eine|wegen des|wegen der|wegen eines|wegen einer|wegen|teilnahme (?:an|am)|besuche?)\s+(.+?)(?=\s+(?:nach|in|am|vom|um|ab|mit (?:dem|der|meinem|meiner|einem|einer)\s+(?:auto|zug|pkw|wagen|bahn|flug\w*|flieger|bus|taxi|miet\w*|leih\w*|firmen\w*|dienst\w*|fahrrad|rad|ice|s-bahn|u-bahn|motorrad)|und dann|und fahre|und fliege|und nehme|zurück)\b|[.,;]|$)/gi;
  for (const m of text.matchAll(muster)) {
    const phrase = m[1].trim().replace(/^(dem|den|der|die|das|einem|einer|eine)\s+/i, '');
    if (/^(flughafen|bahnhof|hauptbahnhof|hbf|hotel|auto|zug|taxi)\b/i.test(phrase)) continue;
    if (ANLASS_WORT.test(phrase)) {
      const praefix = /^teilnahme/i.test(m[0]) ? 'Teilnahme am ' : '';
      return mitBezeichnung(praefix + phrase);
    }
  }
  const frei = new RegExp(`\\b((?:\\w+-?)?${ANLASS_WORT.source}\\w*(?:\\s+(?:mit|bei|von|des|der|im|zum|zur)\\s+[^.;,]+?)?)(?=\\s+(?:in|nach|am|um|vom|ab)\\b|[.,;]|$)`, 'i').exec(text);
  if (frei) return mitBezeichnung(frei[1].trim());
  return {};
}

function mitBezeichnung(anlass: string): { anlass: string; bezeichnung?: string } {
  const a = grossAnfang(anlass.replace(/\s+/g, ' ').trim()).slice(0, 120);
  const bei = /(?:^|\s)(?:bei|mit)\s+(?:der|dem|den|die|das)?\s*((?:[A-ZÄÖÜ][\p{L}&.-]*\s?){1,5})/u.exec(a);
  return { anlass: a, bezeichnung: bei ? bei[1].trim() : undefined };
}

/** Zerlegt in Satzteile; Punkte nach Zahlen (Datum) trennen nicht */
function satzteile(text: string): { s: string; pos: number }[] {
  const teile: { s: string; pos: number }[] = [];
  const trenner = /(?<!\d)[.;!?](?=\s|$)|,|\s+und\s+(?=(?:ich\s+|dann\s+|danach\s+|anschließend\s+|von\s+|fliege|fahre|nehme|reise|zurück|übernachte|am\s|um\s|mit\s))|\s+(?:danach|anschließend)\s+/gi;
  let start = 0;
  for (const m of text.matchAll(trenner)) {
    const s = text.slice(start, m.index!).trim();
    if (s) teile.push({ s, pos: start });
    start = m.index! + m[0].length;
  }
  const rest = text.slice(start).trim();
  if (rest) teile.push({ s: rest, pos: start });
  return teile;
}

function strecken(teile: { s: string; pos: number }[], startOrt?: string): { liste: ErkannteStrecke[]; ersterVon?: string; globalVm?: Verkehrsmittel } {
  const liste: ErkannteStrecke[] = [];
  let ort = startOrt;
  let offenesVm: Verkehrsmittel | undefined;
  let ersterVon: string | undefined;
  let globalVm: Verkehrsmittel | undefined;
  for (const { s } of teile) {
    const vm = vmIn(s);
    if (vm && !globalVm) globalVm = vm;
    let von: string | undefined;
    const mv = /\b(?:von|ab|aus)\s+(?!dort|da\b|hier|zu\s?hause|daheim|der\b|dem\b|meine\w*)/i.exec(s);
    if (mv) von = leseOrt(s, mv.index + mv[0].length);
    if (/\bvon dort|\bab dort|\bvon da\b/i.test(s)) von = undefined;
    let nach: string | undefined;
    const flughafen = /\bzum\s+(flughafen|bahnhof|hauptbahnhof|hbf)\b(?:\s+(?:in\s+)?)?/i.exec(s);
    const mn = /\b(?:nach|bis)\s+/i.exec(s);
    if (mn) {
      const o = leseOrt(s, mn.index + mn[0].length);
      if (o) nach = o;
      else if (/^nach\s+hause/i.test(s.slice(mn.index))) nach = '__start__';
    }
    if (!nach && flughafen) {
      const o = leseOrt(s, flughafen.index + flughafen[0].length);
      const art = grossAnfang(flughafen[1].toLowerCase() === 'hbf' ? 'Hauptbahnhof' : flughafen[1].toLowerCase());
      nach = o ? `${art} ${o}` : art;
    }
    if (von && !ersterVon && !liste.length) ersterVon = von;
    if (nach) {
      liste.push({ von: von ?? ort, nach, vm: vm ?? offenesVm, km: kmIn(s), preisCent: /hotel|übernacht|gebühr/i.test(s) ? undefined : betragIn(s) });
      ort = nach;
      offenesVm = undefined;
    } else if (vm) {
      offenesVm = vm;
      // Preis/Kilometer ohne Ziel gehören zur letzten Strecke mit diesem Verkehrsmittel
      const letzte = [...liste].reverse().find((x) => x.vm === vm);
      if (letzte) {
        letzte.km ??= kmIn(s);
        letzte.preisCent ??= /hotel|übernacht|gebühr/i.test(s) ? undefined : betragIn(s);
        offenesVm = undefined;
      }
    }
  }
  return { liste, ersterVon, globalVm: globalVm ?? offenesVm };
}

export function analysiere(eingabe: string, heute: string): Erkannt {
  const text = eingabe
    .replace(/\s+/g, ' ')
    .replace(/(\d)\s*€/g, '$1 Euro')
    .replace(/[„“”]/g, '"')
    .trim();
  const e: Erkannt = { hin: [], rueck: [], rueckUmgekehrt: false, kosten: [] };
  if (!text) return e;

  // Hin- und Rückreise trennen
  const rueckRe = /\b(rückreise|rückfahrt|rückflug|heimreise|heimfahrt|zurück|nach hause|heim)\b/i;
  const mr = rueckRe.exec(text);
  const hinText = mr ? text.slice(0, mr.index) : text;
  const rueckText = mr ? text.slice(mr.index) : '';

  // Datum und Uhrzeit
  const { daten, spanne } = findeDaten(text, heute);
  const zeiten = findeZeiten(text);
  const grenze = mr ? mr.index : Infinity;
  if (spanne) {
    e.hinDatum = spanne[0].wert;
    e.rueckDatum = spanne[1].wert;
  } else {
    e.hinDatum = daten.find((d) => d.pos < grenze)?.wert ?? daten[0]?.wert;
    const rd = daten.find((d) => d.pos >= grenze) ?? daten.filter((d) => d.wert !== e.hinDatum)[0];
    e.rueckDatum = rd?.wert;
  }
  if (!e.rueckDatum && e.hinDatum && /\b(am selben tag|am gleichen tag|noch am selben|abends zurück|am abend zurück|tagesreise|eintägig|zurück am abend|nachmittags zurück)\b/i.test(text)) e.rueckDatum = e.hinDatum;
  e.hinZeit = zeiten.find((z) => z.pos < grenze)?.wert;
  e.rueckZeit = zeiten.find((z) => z.pos >= grenze)?.wert;

  // Startpunkt
  if (/\b(von|ab)\s+(zu\s?hause|daheim|meiner wohnung|der wohnung)\b/i.test(hinText)) e.start = { typ: 'wohnung' };
  else if (/\b(vom|ab|aus dem)\s+(büro|firmensitz|betrieb|unternehmen)\b|\bvon der (firma|kanzlei|arbeit)\b|\bab (firma|kanzlei)\b/i.test(hinText)) e.start = { typ: 'firmensitz' };

  // Strecken
  const hinTeile = satzteile(hinText);
  const hin = strecken(hinTeile);
  e.hin = hin.liste.map((x) => ({ ...x, nach: x.nach === '__start__' ? x.nach : x.nach }));
  if (hin.ersterVon && !e.start) e.start = { typ: 'ort', ort: hin.ersterVon };
  if (rueckText) {
    const r = strecken(satzteile(rueckText));
    e.rueck = r.liste.filter((x) => x.nach !== '__start__' || r.liste.length > 1);
    e.rueckUmgekehrt = e.rueck.length === 0;
    if (e.rueck.length && e.rueck[0].von === undefined && e.hin.length) e.rueck[0].von = e.hin[e.hin.length - 1].nach;
  }

  // Reiseziel: letzte Station der Hinreise, sonst "in <Ort>"
  const anlass = findeAnlass(text);
  e.anlass = anlass.anlass;
  e.zielBezeichnung = anlass.bezeichnung;
  const letzte = [...e.hin].reverse().find((x) => x.nach !== '__start__' && !/^(Flughafen|Bahnhof|Hauptbahnhof)$/.test(x.nach));
  if (letzte) e.zielOrt = letzte.nach;
  if (!e.zielOrt) {
    for (const m of hinText.matchAll(/\b(?:in|nach)\s+/gi)) {
      const o = leseOrt(hinText, m.index! + m[0].length);
      if (o && !/^(Der|Die|Das)$/.test(o)) {
        e.zielOrt = o;
        break;
      }
    }
  }
  if (e.zielOrt) {
    e.zielLand = landImText(text) ?? landFuerOrt(e.zielOrt);
    // Strecke vom Startpunkt zum Ziel, wenn nur Ziel und Verkehrsmittel genannt wurden
    if (!e.hin.length) e.hin.push({ von: hin.ersterVon, nach: e.zielOrt, vm: hin.globalVm, km: kmIn(hinText), preisCent: /hotel|übernacht|gebühr/i.test(hinText) ? undefined : betragIn(hinText) });
  }
  if (mr && !e.rueck.length) e.rueckUmgekehrt = true;
  if (!mr && e.rueckDatum && e.hin.length) e.rueckUmgekehrt = true;

  // Übernachtung
  if (/\b(übernacht\w*|hotel|pension|unterkunft|gasthof|nächte|nacht im)\b/i.test(text)) {
    const name = /\b((?:Hotel|Pension|Gasthof|Gasthaus|Hostel|Motel|Apartment|Appartement|Residenz|Hof)(?:\s+(?:[A-ZÄÖÜ][\p{L}&'-]*|am|an|im|zum|zur|zu|de|la|le|des|der|die|das)){0,5})/u.exec(text);
    let hotelName = name?.[1]?.replace(/\s+(am|an|im|zum|zur|zu|de|la|le|des|der|die|das)$/i, '').trim();
    if (hotelName && /^(Hotel|Pension|Gasthof|Gasthaus)$/.test(hotelName)) hotelName = undefined;
    const n = /\b(\d+|ein|eine|zwei|drei|vier|fünf|fuenf|sechs|sieben|acht|neun|zehn)\s+(nächte|nacht|übernachtungen)\b/i.exec(text);
    const naechte = n ? (/^\d+$/.test(n[1]) ? Number(n[1]) : ZAHLWORT[n[1].toLowerCase()]) : undefined;
    const satz = satzteile(text).find((t) => /hotel|übernacht|pension|unterkunft/i.test(t.s))?.s ?? '';
    e.hotel = {
      name: hotelName,
      naechte,
      fruehstueck: /ohne frühstück/i.test(text) ? false : /\b(mit|inklusive|inkl\.?|samt)\s+frühstück|frühstück\s+(ist\s+)?(inklusive|inbegriffen|dabei|enthalten)/i.test(text) ? true : undefined,
      preisCent: betragIn(satz),
    };
  }

  // Gebühren (Seminar, Kongress, Eintritt …)
  for (const t of satzteile(text)) {
    const g = /\b([\p{L}-]*(?:gebühr|eintritt|ticket für die messe|messeticket|teilnahmebeitrag)[\p{L}-]*)/iu.exec(t.s);
    const betrag = betragIn(t.s);
    if (g && betrag) e.kosten.push({ beschreibung: grossAnfang(g[1]), betragCent: betrag, seminar: /seminar|kongress|tagung|teilnahme|schulung|kurs|fortbildung/i.test(t.s) });
  }

  const ks = /\b(?:kostenstelle|projekt(?:nummer)?)\s*:?\s*([\w-]+)/i.exec(text);
  if (ks) e.kostenstelle = ks[1];

  // Name der Reise
  if (e.anlass || e.zielOrt) {
    const kurz = e.anlass && e.anlass.length <= 32 ? e.anlass : undefined;
    e.name = kurz ? (e.zielOrt && !normalize(kurz).includes(normalize(e.zielOrt)) ? `${kurz} ${e.zielOrt}` : kurz) : e.zielOrt ? `Reise nach ${e.zielOrt}` : e.anlass?.slice(0, 40);
  }
  return e;
}
