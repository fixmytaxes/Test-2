import { describe, expect, it } from 'vitest';
import { photonZuVorschlag } from '../src/lib/adressen';

describe('Adressvorschläge (OpenStreetMap/Photon)', () => {
  it('Hausadresse als Adresspunkt (osm_key place/house) liefert Straße, PLZ und Ort', () => {
    const v = photonZuVorschlag({
      properties: { osm_key: 'place', osm_value: 'house', type: 'house', street: 'Wilhelmstraße', housenumber: '12', postcode: '65183', city: 'Wiesbaden', countrycode: 'DE' },
    })!;
    expect(v.ort).toEqual({ bezeichnung: undefined, strasse: 'Wilhelmstraße 12', plz: '65183', ort: 'Wiesbaden', land: 'DE' });
    expect(v.stadt).toBe(false);
  });

  it('Gebäude mit Adresse', () => {
    const v = photonZuVorschlag({ properties: { osm_key: 'building', osm_value: 'yes', type: 'house', street: 'Rennweg', housenumber: '3', postcode: '6020', city: 'Innsbruck', countrycode: 'AT' } })!;
    expect(v.ort).toMatchObject({ strasse: 'Rennweg 3', plz: '6020', ort: 'Innsbruck', land: 'AT' });
  });

  it('Straße ohne Hausnummer', () => {
    const v = photonZuVorschlag({ properties: { osm_key: 'highway', osm_value: 'residential', type: 'street', name: 'Kaiserstraße', postcode: '60311', city: 'Frankfurt am Main', countrycode: 'DE' } })!;
    expect(v.ort).toMatchObject({ strasse: 'Kaiserstraße', plz: '60311', ort: 'Frankfurt am Main' });
  });

  it('Stadt ohne PLZ', () => {
    const v = photonZuVorschlag({ properties: { osm_key: 'place', osm_value: 'city', type: 'city', name: 'Innsbruck', postcode: '6020', countrycode: 'AT' } })!;
    expect(v.ort).toMatchObject({ strasse: '', plz: '', ort: 'Innsbruck', land: 'AT' });
    expect(v.stadt).toBe(true);
  });
});

import { afterEach, vi } from 'vitest';
import { vorschlagDetails, vorschlagUebernehmen } from '../src/lib/adressen';

describe('Vorschlag übernehmen', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('Auswahl im Straßenfeld füllt Straße, PLZ, Ort und Land', () => {
    const n = vorschlagUebernehmen({ strasse: 'Wilhelm', plz: '', ort: '', land: 'DE' }, { strasse: 'Wilhelmstraße 12', plz: '65183', ort: 'Wiesbaden', land: 'DE' });
    expect(n).toMatchObject({ strasse: 'Wilhelmstraße 12', plz: '65183', ort: 'Wiesbaden', land: 'DE' });
  });

  it('ersetzt eine alte PLZ/Ort durch die des Vorschlags', () => {
    const n = vorschlagUebernehmen({ strasse: 'Renn', plz: '65183', ort: 'Wiesbaden', land: 'DE' }, { strasse: 'Rennweg 3', plz: '6020', ort: 'Innsbruck', land: 'AT' });
    expect(n).toMatchObject({ strasse: 'Rennweg 3', plz: '6020', ort: 'Innsbruck', land: 'AT' });
  });

  it('behält eine eingetippte Hausnummer, wenn der Vorschlag nur die Straße kennt', () => {
    const n = vorschlagUebernehmen({ strasse: 'Kaiserstr 27a', ort: '', land: 'DE' }, { strasse: 'Kaiserstraße', plz: '60311', ort: 'Frankfurt am Main', land: 'DE' });
    expect(n).toMatchObject({ strasse: 'Kaiserstraße 27a', plz: '60311', ort: 'Frankfurt am Main' });
  });

  it('lässt keine fremde PLZ stehen, wenn der Vorschlag in einem anderen Ort liegt und keine PLZ hat', () => {
    const n = vorschlagUebernehmen({ strasse: 'Haupt', plz: '65183', ort: 'Wiesbaden', land: 'DE' }, { strasse: 'Hauptstraße 1', plz: '', ort: 'Mainz', land: 'DE' });
    expect(n.plz).toBe('');
    expect(n.ort).toBe('Mainz');
  });

  it('ergänzt eine fehlende PLZ über die Koordinate', async () => {
    const fetchMock = vi.fn(async (_url: string) => new Response(JSON.stringify({ features: [{ properties: { postcode: '55116', city: 'Mainz' } }] }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    const v = photonZuVorschlag({ geometry: { coordinates: [8.27, 50.0] }, properties: { type: 'house', osm_key: 'place', street: 'Ludwigsstraße', housenumber: '8', city: 'Mainz', countrycode: 'DE' } })!;
    const o = await vorschlagDetails(v);
    expect(o).toMatchObject({ strasse: 'Ludwigsstraße 8', plz: '55116', ort: 'Mainz' });
    expect(String(fetchMock.mock.calls[0][0])).toContain('/reverse?lon=8.27&lat=50');
  });
});
