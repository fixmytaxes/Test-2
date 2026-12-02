import { useEffect, useId, useRef, useState } from 'react';
import type { Anhang, Betragszeile, Bezahlt, Ort, UstKey } from '../types';
import { useStore } from '../store';
import { fmtGroesse, istBild, istPdf } from '../lib/images';
import { android, blobZuBase64 } from '../lib/plattform';
import { normalize } from '../lib/util';
import { aktiverAnbieter, QUELLE_TEXT, sucheAdressen, vorschlagDetails, vorschlagUebernehmen, type SuchArt, type Vorschlag } from '../lib/adressen';
import { fmtEUR, sumBrutto, UST_LABEL } from '../lib/money';
import { CountrySelect, Field, Icon, MoneyInput, Segmented, Select, TextInput } from './ui';

/** Belege/Dokumente: Datei hochladen oder mit der Kamera fotografieren */
export function Anhaenge({ werte, onChange, ro, label = 'Belege', pflichtHinweis }: { werte: Anhang[]; onChange: (a: Anhang[]) => void; ro?: boolean; label?: string; pflichtHinweis?: boolean }) {
  const { speichereDatei, ladeDatei, toast } = useStore();
  const datei = useRef<HTMLInputElement>(null);
  const kamera = useRef<HTMLInputElement>(null);
  const [laedt, setLaedt] = useState(false);

  const hinzu = async (files: FileList | null) => {
    if (!files?.length) return;
    setLaedt(true);
    try {
      const neu: Anhang[] = [];
      for (const f of Array.from(files)) {
        if (f.size > 25 * 1024 * 1024) {
          toast(`${f.name} ist größer als 25 MB und wurde nicht übernommen.`, 'fehler');
          continue;
        }
        const { anhang, hinweis } = await speichereDatei(f);
        if (hinweis) toast(hinweis, 'fehler');
        neu.push(anhang);
      }
      if (neu.length) onChange([...werte, ...neu]);
    } catch (e) {
      toast('Datei konnte nicht gespeichert werden: ' + (e as Error).message, 'fehler');
    } finally {
      setLaedt(false);
      if (datei.current) datei.current.value = '';
      if (kamera.current) kamera.current.value = '';
    }
  };

  return (
    <div className="anhaenge">
      <div className="anhaenge-kopf">
        <span className="anhaenge-label">
          <Icon name="clip" size={15} /> {label}
          {pflichtHinweis && !werte.length && <span className="fehlt">fehlt</span>}
        </span>
        {!ro && (
          <div className="anhaenge-btns">
            <button type="button" className="btn btn-klein" onClick={() => kamera.current?.click()} disabled={laedt}>
              <Icon name="camera" size={16} /> Foto
            </button>
            <button type="button" className="btn btn-klein" onClick={() => datei.current?.click()} disabled={laedt}>
              <Icon name="file" size={16} /> Datei
            </button>
            <input ref={kamera} type="file" accept="image/*" capture="environment" hidden onChange={(e) => hinzu(e.target.files)} />
            <input ref={datei} type="file" accept="image/*,application/pdf" multiple hidden onChange={(e) => hinzu(e.target.files)} />
          </div>
        )}
      </div>
      {laedt && <div className="anhaenge-laedt">Wird gespeichert …</div>}
      {werte.length > 0 && (
        <ul className="anhang-liste">
          {werte.map((a) => (
            <AnhangKachel key={a.id} a={a} ladeDatei={ladeDatei} onRemove={ro ? undefined : () => onChange(werte.filter((x) => x.id !== a.id))} />
          ))}
        </ul>
      )}
    </div>
  );
}

function AnhangKachel({ a, ladeDatei, onRemove }: { a: Anhang; ladeDatei: (id: string) => Promise<Blob | undefined>; onRemove?: () => void }) {
  const [url, setUrl] = useState<string>();
  useEffect(() => {
    let u: string | undefined;
    let aktiv = true;
    void ladeDatei(a.id).then((b) => {
      if (b && aktiv) {
        u = URL.createObjectURL(b);
        setUrl(u);
      }
    });
    return () => {
      aktiv = false;
      if (u) URL.revokeObjectURL(u);
    };
  }, [a.id, ladeDatei]);
  return (
    <li className="anhang">
      <a
        className="anhang-link"
        href={url}
        target="_blank"
        rel="noreferrer"
        title={`${a.name} öffnen`}
        onClick={(ev) => {
          const app = android();
          if (!app) return;
          ev.preventDefault();
          void ladeDatei(a.id).then(async (b) => b && app.openFile(a.name, a.typ || b.type, await blobZuBase64(b)));
        }}
      >
        {istBild(a.typ) && url ? <img src={url} alt="" /> : <span className="anhang-typ">{istPdf(a.typ) ? 'PDF' : <Icon name="file" />}</span>}
        <span className="anhang-name">
          {a.name}
          <small>{fmtGroesse(a.groesse)}</small>
        </span>
      </a>
      {onRemove && (
        <button type="button" className="icon-btn" onClick={onRemove} aria-label={`${a.name} entfernen`}>
          <Icon name="x" size={16} />
        </button>
      )}
    </li>
  );
}

const UST_OPTIONEN: { value: UstKey; label: string }[] = (['19', '7', '0', 'ausl'] as UstKey[]).map((k) => ({ value: k, label: UST_LABEL[k] }));

/** Bruttobetrag mit Umsatzsteuersatz; optional auf mehrere Steuersätze aufteilbar */
export function BetragEditor({ werte, onChange, standardUst, label = 'Betrag (brutto)', pflicht = true, hinweis }: { werte: Betragszeile[]; onChange: (b: Betragszeile[]) => void; standardUst: UstKey; label?: string; pflicht?: boolean; hinweis?: string }) {
  const zeilen = werte.length ? werte : [{ ust: standardUst, bruttoCent: 0 }];
  const setze = (i: number, z: Partial<Betragszeile>) => onChange(zeilen.map((x, j) => (i === j ? { ...x, ...z } : x)));
  return (
    <div className="betrag-editor">
      {zeilen.map((z, i) => (
        <div className="betrag-zeile" key={i}>
          <Field label={i === 0 ? label : `Teilbetrag ${i + 1}`} pflicht={pflicht && i === 0} hinweis={i === 0 ? hinweis : undefined}>
            {(id) => <MoneyInput id={id} value={z.bruttoCent} onChange={(c) => setze(i, { bruttoCent: c })} placeholder="0,00" />}
          </Field>
          <Field label="Umsatzsteuer">{(id) => <Select id={id} value={z.ust} onChange={(v) => setze(i, { ust: v })} options={UST_OPTIONEN} />}</Field>
          {zeilen.length > 1 && (
            <button type="button" className="icon-btn betrag-weg" aria-label="Teilbetrag entfernen" onClick={() => onChange(zeilen.filter((_, j) => j !== i))}>
              <Icon name="x" size={16} />
            </button>
          )}
        </div>
      ))}
      <div className="betrag-fuss">
        <button type="button" className="link-btn" onClick={() => onChange([...zeilen, { ust: zeilen[0].ust === '19' ? '7' : '19', bruttoCent: 0 }])}>
          <Icon name="plus" size={14} /> Weiteren Steuersatz
        </button>
        {zeilen.length > 1 && <span className="betrag-summe">Summe {fmtEUR(sumBrutto(zeilen))}</span>}
      </div>
    </div>
  );
}

export function BezahltWahl({ value, onChange }: { value: Bezahlt; onChange: (v: Bezahlt) => void }) {
  return (
    <Field label="Bezahlt">
      {() => (
        <Segmented
          klein
          label="Bezahlt"
          value={value}
          onChange={onChange}
          options={[
            { value: 'privat', label: 'Privat verauslagt' },
            { value: 'firma', label: 'Firmenkarte/-konto' },
          ]}
        />
      )}
    </Field>
  );
}

/** Ortsangabe: Ort und Land, optional mit Anschrift. Straße und Ort schlagen beim Tippen Adressen vor. */
export function OrtFelder({ ort, onChange, pflicht, mitAdresse, kurz, labelOrt = 'Ort', mitBezeichnung, ohneBezeichnung }: { ort: Ort; onChange: (o: Ort) => void; pflicht?: boolean; mitAdresse?: boolean; kurz?: boolean; labelOrt?: string; mitBezeichnung?: string; ohneBezeichnung?: boolean }) {
  const [adresse, setAdresse] = useState(!!(mitAdresse || ort.strasse || ort.plz));
  useEffect(() => {
    if (ort.strasse || ort.plz) setAdresse(true);
  }, [ort.strasse, ort.plz]);
  const set = (p: Partial<Ort>) => onChange({ ...ort, ...p });
  // Auswahl eines Vorschlags übernimmt alle Adressteile gemeinsam; eine eigene Bezeichnung bleibt erhalten
  const uebernehmen = (o: Ort) => {
    onChange(vorschlagUebernehmen(ort, o));
    if (o.strasse || o.plz) setAdresse(true);
  };
  return (
    <div className="ort-felder">
      {(mitBezeichnung || (adresse && !kurz && !ohneBezeichnung)) && (
        <Field label={mitBezeichnung ?? 'Bezeichnung (optional)'} className="span-2">
          {(id) => <TextInput id={id} value={ort.bezeichnung} onChange={(v) => set({ bezeichnung: v })} placeholder="z. B. Firma, Flughafen, Bahnhof, Messegelände" />}
        </Field>
      )}
      {adresse && (
        <Field label="Straße, Hausnr." className="span-2" hinweis={<VorschlagHinweis />}>
          {(id) => <AdressEingabe id={id} art="adresse" land={ort.land} value={ort.strasse ?? ''} onChange={(v) => set({ strasse: v })} onAuswahl={uebernehmen} autoComplete="off" placeholder="Straße eingeben – Vorschläge erscheinen" />}
        </Field>
      )}
      <div className="ort-zeile">
        {adresse && (
          <Field label="PLZ" className="plz">
            {(id) => <TextInput id={id} value={ort.plz} onChange={(v) => set({ plz: v })} inputMode="numeric" autoComplete="off" />}
          </Field>
        )}
        <Field label={labelOrt} pflicht={pflicht} className="ort">
          {(id) => (
            <AdressEingabe
              id={id}
              art="ort"
              land={ort.land}
              value={ort.ort}
              onChange={(v) => {
                // Wird ein ganz anderer Ort eingetippt, gehören Straße/PLZ/Bezeichnung nicht mehr dazu
                const a = normalize(ort.ort);
                const n = normalize(v);
                const anders = !!a && (!n || a[0] !== n[0]);
                set(anders && (ort.strasse || ort.plz) ? { ort: v, strasse: '', plz: '', bezeichnung: undefined } : { ort: v });
              }}
              onAuswahl={(o) => {
                // anderer Ort gewählt: alte Straße/PLZ nicht stehen lassen
                const andererOrt = o.ort !== ort.ort;
                const basis = andererOrt && !o.strasse ? { ...ort, strasse: '', plz: '' } : ort;
                onChange(vorschlagUebernehmen(basis, o));
                if (o.strasse || o.plz) setAdresse(true);
              }}
              autoComplete="off"
            />
          )}
        </Field>
        <Field label="Land" pflicht={pflicht} className="land">
          {(id) => <CountrySelect id={id} value={ort.land || 'DE'} onChange={(v) => set({ land: v })} />}
        </Field>
      </div>
      {!adresse && !kurz && (
        <button type="button" className="link-btn" onClick={() => setAdresse(true)}>
          <Icon name="plus" size={14} /> Anschrift ergänzen
        </button>
      )}
    </div>
  );
}

function VorschlagHinweis() {
  const { einstellungen } = useStore();
  const a = aktiverAnbieter(einstellungen);
  if (!a) return null;
  return <>Vorschlag antippen, dann werden Straße, PLZ, Ort und Land gemeinsam übernommen.</>;
}

/** Texteingabe mit Adressvorschlägen (Google Maps oder OpenStreetMap) */
export function AdressEingabe({ id, value, onChange, onAuswahl, art, land, placeholder, autoComplete }: { id?: string; value: string; onChange: (v: string) => void; onAuswahl: (o: Ort) => void; art: SuchArt; land?: string; placeholder?: string; autoComplete?: string }) {
  const { einstellungen } = useStore();
  const [liste, setListe] = useState<Vorschlag[]>([]);
  const [quelle, setQuelle] = useState<'google' | 'osm'>('osm');
  const [hinweis, setHinweis] = useState<string>();
  const [offen, setOffen] = useState(false);
  const [aktiv, setAktiv] = useState(-1);
  const [laedt, setLaedt] = useState(false);
  const timer = useRef<number>();
  const anfrage = useRef(0);
  const listId = useId();
  const anbieter = aktiverAnbieter(einstellungen);

  useEffect(() => () => window.clearTimeout(timer.current), []);

  const suchen = (text: string) => {
    window.clearTimeout(timer.current);
    if (!anbieter || text.trim().length < 3) {
      setListe([]);
      setOffen(false);
      return;
    }
    timer.current = window.setTimeout(async () => {
      const nr = ++anfrage.current;
      setLaedt(true);
      try {
        const r = await sucheAdressen(text.trim(), art, einstellungen, land);
        if (nr !== anfrage.current) return;
        setListe(r.vorschlaege);
        setQuelle(r.quelle);
        setHinweis(r.hinweis);
        setAktiv(-1);
        setOffen(true);
      } catch (err) {
        if (nr !== anfrage.current) return;
        setListe([]);
        setHinweis((err as Error).message);
        setOffen(true);
      } finally {
        if (nr === anfrage.current) setLaedt(false);
      }
    }, 300);
  };

  const waehle = async (v: Vorschlag) => {
    anfrage.current++;
    setOffen(false);
    setListe([]);
    try {
      onAuswahl(await vorschlagDetails(v));
    } catch (err) {
      setHinweis((err as Error).message);
    }
  };

  return (
    <div className="autocomplete">
      <input
        id={id}
        type="text"
        role="combobox"
        aria-expanded={offen && liste.length > 0}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={aktiv >= 0 ? `${listId}-${aktiv}` : undefined}
        autoComplete={autoComplete ?? 'off'}
        placeholder={placeholder}
        value={value ?? ''}
        onChange={(e) => {
          onChange(e.target.value);
          suchen(e.target.value);
        }}
        onFocus={() => liste.length && setOffen(true)}
        onBlur={() => window.setTimeout(() => setOffen(false), 180)}
        onKeyDown={(e) => {
          if (!offen || !liste.length) return;
          if (e.key === 'ArrowDown') {
            e.preventDefault();
            setAktiv((a) => (a + 1) % liste.length);
          } else if (e.key === 'ArrowUp') {
            e.preventDefault();
            setAktiv((a) => (a <= 0 ? liste.length - 1 : a - 1));
          } else if (e.key === 'Enter' && aktiv >= 0) {
            e.preventDefault();
            void waehle(liste[aktiv]);
          } else if (e.key === 'Escape') {
            setOffen(false);
          }
        }}
      />
      {laedt && <span className="autocomplete-laedt" aria-hidden="true" />}
      {offen && (liste.length > 0 || hinweis) && (
        <ul className="vorschlaege" role="listbox" id={listId}>
          {liste.map((v, i) => (
            <li
              key={v.id + i}
              id={`${listId}-${i}`}
              role="option"
              aria-selected={i === aktiv}
              className={i === aktiv ? 'aktiv' : undefined}
              onMouseDown={(e) => e.preventDefault()}
              onClick={() => void waehle(v)}
            >
              <Icon name={v.stadt ? 'pin' : 'home'} size={16} />
              <span>
                <strong>{v.titel}</strong>
                {v.zusatz && <small>{v.zusatz}</small>}
              </span>
            </li>
          ))}
          {!liste.length && <li className="vorschlag-leer">{hinweis ? 'Keine Vorschläge' : 'Keine Vorschläge gefunden'}</li>}
          <li className="vorschlag-quelle" aria-hidden="true">
            {QUELLE_TEXT[quelle]}
            {hinweis ? ` · ${hinweis}` : ''}
          </li>
        </ul>
      )}
    </div>
  );
}

export function mapsLink(von: Ort, nach: Ort): string {
  const t = (o: Ort) => [o.strasse, [o.plz, o.ort].filter(Boolean).join(' '), o.land].filter(Boolean).join(', ');
  return `https://www.google.com/maps/dir/?api=1&origin=${encodeURIComponent(t(von))}&destination=${encodeURIComponent(t(nach))}`;
}
