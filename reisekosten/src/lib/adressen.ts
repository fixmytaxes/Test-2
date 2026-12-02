// Adressvorschläge beim Tippen.
// - Google Maps (Places API, neu) über die Maps JavaScript API – benötigt einen eigenen API-Schlüssel
// - OpenStreetMap über den freien Photon-Dienst (photon.komoot.io) – ohne Schlüssel
// Eine Auswahl liefert Straße, Hausnummer, PLZ, Ort und Land zusammen, damit z. B. keine falsche PLZ entsteht.
import type { Einstellungen, Ort } from '../types';
import { countryName } from '../data/countries';

export type SuchArt = 'adresse' | 'ort';

export interface Vorschlag {
  id: string;
  titel: string;
  zusatz: string;
  quelle: 'google' | 'osm';
  /** bei OpenStreetMap sofort vorhanden, bei Google erst nach Auswahl (Place Details) */
  ort?: Ort;
  /** Google-Vorhersage (placePrediction) */
  ref?: unknown;
  /** Ort-/Stadtebene (keine genaue Anschrift) */
  stadt?: boolean;
  /** [Länge, Breite] – für das Nachschlagen einer fehlenden PLZ */
  koord?: [number, number];
}

export interface SuchErgebnis {
  vorschlaege: Vorschlag[];
  quelle: 'google' | 'osm';
  hinweis?: string;
}

export const QUELLE_TEXT: Record<'google' | 'osm', string> = {
  google: 'Vorschläge von Google',
  osm: 'Vorschläge: © OpenStreetMap-Mitwirkende (Photon)',
};

export function aktiverAnbieter(e: Pick<Einstellungen, 'adressen'>): 'google' | 'osm' | null {
  const a = e.adressen ?? { anbieter: 'osm', googleKey: '' };
  if (a.anbieter === 'aus') return null;
  if (a.anbieter === 'google' && a.googleKey.trim()) return 'google';
  return 'osm';
}

// ---------------------------------------------------------------- OpenStreetMap (Photon)

const PHOTON = 'https://photon.komoot.io/api/';
// grobe Landesmitte als Gewichtung der Ergebnisse
const MITTE: Record<string, [number, number]> = {
  DE: [51.16, 10.45], AT: [47.6, 14.1], CH: [46.8, 8.2], FR: [46.6, 2.4], IT: [42.8, 12.6], ES: [40.2, -3.6], NL: [52.2, 5.5],
  BE: [50.6, 4.6], LU: [49.8, 6.1], PL: [52.1, 19.4], CZ: [49.8, 15.5], DK: [56.0, 10.0], GB: [53.0, -1.5], US: [39.8, -98.6],
};
const STADT_TYPEN = ['city', 'town', 'village', 'locality', 'district', 'county'];

interface PhotonFeature {
  geometry?: { coordinates?: [number, number] };
  properties: {
    name?: string; street?: string; housenumber?: string; postcode?: string; city?: string; district?: string;
    locality?: string; county?: string; state?: string; countrycode?: string; type?: string; osm_key?: string; osm_value?: string;
    osm_id?: number;
  };
}

export function photonZuVorschlag(f: PhotonFeature): Vorschlag | null {
  const p = f.properties ?? {};
  const typ = p.type ?? '';
  const land = (p.countrycode || 'DE').toUpperCase();
  // Maßgeblich ist der Typ: Adresspunkte haben oft osm_key "place" (osm_value "house"), sind aber keine Orte
  const stadt = STADT_TYPEN.includes(typ);
  const strasse = p.street ? [p.street, p.housenumber].filter(Boolean).join(' ') : typ === 'street' ? p.name ?? '' : '';
  const ort = (stadt ? p.name : '') || p.city || p.locality || p.district || p.county || '';
  const poi = !stadt && typ !== 'street' && !!p.name && p.osm_key !== 'building' && p.osm_key !== 'place' && p.name !== p.street;
  const bezeichnung = poi ? p.name : undefined;
  if (!ort && !strasse) return null;
  const o: Ort = { bezeichnung, strasse, plz: stadt ? '' : p.postcode ?? '', ort, land };
  const titel = bezeichnung || strasse || ort;
  const zusatz = [bezeichnung ? strasse : '', [stadt ? '' : p.postcode, titel === ort ? '' : ort].filter(Boolean).join(' '), stadt ? p.state ?? '' : '', countryName(land)]
    .filter(Boolean)
    .join(', ');
  const k = f.geometry?.coordinates;
  return { id: `osm-${p.osm_id ?? titel}-${o.plz}`, titel, zusatz, quelle: 'osm', ort: o, stadt, koord: k && k.length === 2 ? [k[0], k[1]] : undefined };
}

/** Fehlende PLZ (und ggf. Ort) über die Koordinate nachschlagen */
async function photonPlz(koord: [number, number]): Promise<{ plz?: string; ort?: string }> {
  const q = new URLSearchParams({ lon: String(koord[0]), lat: String(koord[1]), lang: 'de', limit: '1' });
  const res = await fetch(`https://photon.komoot.io/reverse?${q}`, { signal: typeof AbortSignal !== 'undefined' && 'timeout' in AbortSignal ? AbortSignal.timeout(5000) : undefined });
  if (!res.ok) return {};
  const j = (await res.json()) as { features?: PhotonFeature[] };
  const p = j.features?.[0]?.properties;
  return { plz: p?.postcode, ort: p?.city || p?.locality || p?.district };
}

async function photonSuche(text: string, art: SuchArt, land?: string): Promise<Vorschlag[]> {
  const q = new URLSearchParams({ q: text, lang: 'de', limit: '8' });
  const m = MITTE[land || 'DE'];
  if (m) {
    q.set('lat', String(m[0]));
    q.set('lon', String(m[1]));
  }
  let res: Response;
  try {
    res = await fetch(`${PHOTON}?${q}`, { signal: typeof AbortSignal !== 'undefined' && 'timeout' in AbortSignal ? AbortSignal.timeout(6000) : undefined });
  } catch {
    throw new Error('Adressdienst nicht erreichbar (offline?) – Adresse bitte von Hand eingeben');
  }
  if (!res.ok) throw new Error(`Adressdienst antwortet mit ${res.status}`);
  const j = (await res.json()) as { features?: PhotonFeature[] };
  const liste = (j.features ?? []).map(photonZuVorschlag).filter((v): v is Vorschlag => !!v);
  const gesehen = new Set<string>();
  const eindeutig = liste.filter((v) => {
    const k = `${v.titel}|${v.zusatz}`;
    if (gesehen.has(k)) return false;
    gesehen.add(k);
    return true;
  });
  // Für reine Ortsfelder Städte zuerst, für Anschriften genaue Adressen zuerst
  return eindeutig.sort((a, b) => (art === 'ort' ? Number(!!b.stadt) - Number(!!a.stadt) : Number(!!a.stadt) - Number(!!b.stadt))).slice(0, 7);
}

// ---------------------------------------------------------------- Google Maps (Places API, neu)

/* eslint-disable @typescript-eslint/no-explicit-any */
declare global {
  interface Window {
    google?: any;
    gm_authFailure?: () => void;
    __rkGoogleBereit?: () => void;
  }
}

let googleLaden: Promise<any> | null = null;
let googleSchluessel = '';
let googleFehler = '';

function ladeGoogle(key: string): Promise<any> {
  if (googleLaden && googleSchluessel === key) return googleLaden;
  if (googleLaden && googleSchluessel !== key) {
    // Ein anderer Schlüssel wird erst nach einem Neustart der App wirksam
    googleFehler = 'Geänderter Google-Schlüssel wird nach einem Neustart der App wirksam';
    return googleLaden;
  }
  googleSchluessel = key;
  googleFehler = '';
  googleLaden = new Promise<void>((resolve, reject) => {
    window.gm_authFailure = () => {
      googleFehler = 'Google lehnt den API-Schlüssel ab (Schlüssel, freigegebene APIs oder Website-Beschränkung prüfen)';
    };
    window.__rkGoogleBereit = () => resolve();
    const s = document.createElement('script');
    s.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(key)}&v=weekly&libraries=places&language=de&region=DE&loading=async&callback=__rkGoogleBereit`;
    s.async = true;
    s.onerror = () => {
      googleLaden = null;
      reject(new Error('Google Maps konnte nicht geladen werden (keine Verbindung?)'));
    };
    document.head.appendChild(s);
    setTimeout(() => reject(new Error('Google Maps antwortet nicht')), 15000);
  }).then(() => window.google.maps.importLibrary('places'));
  googleLaden.catch(() => {
    googleLaden = null;
  });
  return googleLaden;
}

let sitzung: any = null;

async function googleSuche(key: string, text: string, art: SuchArt, land?: string): Promise<Vorschlag[]> {
  const places = await ladeGoogle(key);
  if (googleFehler) throw new Error(googleFehler);
  if (!sitzung) sitzung = new places.AutocompleteSessionToken();
  const anfrage: Record<string, unknown> = { input: text, language: 'de', region: (land || 'DE').toLowerCase(), sessionToken: sitzung };
  if (art === 'ort') anfrage.includedPrimaryTypes = ['(cities)'];
  const { suggestions } = await places.AutocompleteSuggestion.fetchAutocompleteSuggestions(anfrage);
  if (googleFehler) throw new Error(googleFehler);
  return (suggestions ?? [])
    .filter((s: any) => s.placePrediction)
    .slice(0, 7)
    .map((s: any) => {
      const p = s.placePrediction;
      return {
        id: 'g-' + p.placeId,
        titel: p.mainText?.text ?? p.text?.text ?? '',
        zusatz: p.secondaryText?.text ?? '',
        quelle: 'google' as const,
        ref: p,
        stadt: art === 'ort',
      };
    });
}

export async function googleDetails(ref: any): Promise<Ort> {
  const place = ref.toPlace();
  await place.fetchFields({ fields: ['addressComponents', 'displayName', 'types'] });
  sitzung = null; // Sitzung endet mit der Auswahl
  const comp = (t: string) => (place.addressComponents ?? []).find((c: any) => (c.types ?? []).includes(t));
  const route = comp('route')?.longText;
  const nr = comp('street_number')?.longText;
  const ort = (comp('locality') ?? comp('postal_town') ?? comp('administrative_area_level_3') ?? comp('sublocality') ?? comp('administrative_area_level_2'))?.longText ?? '';
  const typen: string[] = place.types ?? [];
  const poi = typen.some((t) => ['establishment', 'point_of_interest', 'airport', 'train_station', 'transit_station', 'lodging'].includes(t));
  const stadt = typen.some((t) => ['locality', 'postal_town', 'administrative_area_level_3', 'sublocality'].includes(t)) && !route;
  return {
    bezeichnung: poi && place.displayName ? String(place.displayName) : undefined,
    strasse: route ? [route, nr].filter(Boolean).join(' ') : '',
    plz: stadt ? '' : comp('postal_code')?.longText ?? '',
    ort: ort || (stadt ? String(place.displayName ?? '') : ''),
    land: comp('country')?.shortText ?? 'DE',
  };
}
/* eslint-enable @typescript-eslint/no-explicit-any */

// ---------------------------------------------------------------- Öffentliche Funktionen

export async function sucheAdressen(text: string, art: SuchArt, e: Pick<Einstellungen, 'adressen'>, land?: string): Promise<SuchErgebnis> {
  const anbieter = aktiverAnbieter(e);
  if (!anbieter) return { vorschlaege: [], quelle: 'osm' };
  if (anbieter === 'google') {
    try {
      return { vorschlaege: await googleSuche(e.adressen.googleKey.trim(), text, art, land), quelle: 'google' };
    } catch (err) {
      // Rückfall auf OpenStreetMap, damit die Eingabe weiter unterstützt wird
      return { vorschlaege: await photonSuche(text, art, land), quelle: 'osm', hinweis: (err as Error).message };
    }
  }
  return { vorschlaege: await photonSuche(text, art, land), quelle: 'osm' };
}

export async function vorschlagDetails(v: Vorschlag): Promise<Ort> {
  if (v.ort) {
    // Genaue Anschrift ohne PLZ: über die Koordinate ergänzen
    if (!v.stadt && !v.ort.plz && v.koord) {
      try {
        const r = await photonPlz(v.koord);
        return { ...v.ort, plz: r.plz ?? '', ort: v.ort.ort || r.ort || '' };
      } catch {
        return v.ort;
      }
    }
    return v.ort;
  }
  return googleDetails(v.ref);
}

/**
 * Übernimmt einen Vorschlag in eine bestehende Ortsangabe: Straße, PLZ, Ort und Land kommen aus dem
 * Vorschlag. Eine eingetippte Hausnummer bleibt erhalten, wenn der Vorschlag nur die Straße kennt; eine
 * vorhandene PLZ bleibt nur, wenn der Vorschlag keine liefert und der Ort gleich bleibt.
 */
export function vorschlagUebernehmen(aktuell: Ort, o: Ort): Ort {
  const nr = /\s(\d+\s?[a-zA-Z]?(?:\s?[-/]\s?\d+\s?[a-zA-Z]?)?)\s*$/.exec(' ' + (aktuell.strasse ?? ''))?.[1];
  const strasse = o.strasse && nr && !/\d/.test(o.strasse) ? `${o.strasse} ${nr}` : o.strasse || aktuell.strasse || '';
  const gleicherOrt = !!o.ort && (o.ort === aktuell.ort || !aktuell.ort);
  return {
    ...aktuell,
    strasse,
    plz: o.plz || (gleicherOrt ? aktuell.plz ?? '' : ''),
    ort: o.ort || aktuell.ort,
    land: o.land || aktuell.land || 'DE',
    bezeichnung: aktuell.bezeichnung?.trim() ? aktuell.bezeichnung : o.bezeichnung || aktuell.bezeichnung,
  };
}

/** Erster Treffer für einen Ortsnamen (z. B. aus der Spracheingabe), sonst null */
export async function ersterOrt(name: string, e: Pick<Einstellungen, 'adressen'>, land?: string): Promise<Ort | null> {
  try {
    const r = await sucheAdressen(name, 'ort', e, land);
    const v = r.vorschlaege[0];
    return v ? await vorschlagDetails(v) : null;
  } catch {
    return null;
  }
}

/** Prüft die Einstellung, z. B. den Google-Schlüssel */
export async function testeAnbieter(e: Pick<Einstellungen, 'adressen'>): Promise<string> {
  const anbieter = aktiverAnbieter(e);
  if (!anbieter) return 'Adressvorschläge sind ausgeschaltet.';
  try {
    const r = await sucheAdressen('Wilhelmstraße 1 Wiesbaden', 'adresse', e);
    if (r.hinweis) return `Google nicht verfügbar: ${r.hinweis}. Ersatzweise OpenStreetMap (${r.vorschlaege.length} Vorschläge).`;
    return `${r.quelle === 'google' ? 'Google Maps' : 'OpenStreetMap'} funktioniert (${r.vorschlaege.length} Vorschläge für „Wilhelmstraße 1 Wiesbaden“).`;
  } catch (err) {
    return `Keine Vorschläge abrufbar: ${(err as Error).message}`;
  }
}
