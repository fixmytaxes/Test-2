import { useEffect, useRef, useState } from 'react';
import type { Ort, Reise } from '../../types';
import { useStore } from '../../store';
import { aktiverAnbieter } from '../../lib/adressen';
import { today } from '../../lib/dates';
import { analysiere, type Erkannt } from '../../lib/sprache';
import { orteAufloesen, vorschau, wendeAn, type Punkt, type PunktKey } from '../../lib/spracheAnwenden';
import { sprachModus, starteSpracheingabe } from '../../lib/spracherkennung';
import { cx } from '../../lib/util';
import { Hinweis, Icon, Modal } from '../../components/ui';

const BEISPIEL =
  'Am 9. November fahre ich um 6 Uhr mit dem Auto nach Frankfurt, fliege dann nach Wien und fahre mit dem Mietwagen weiter nach Innsbruck zum Steuerfachkongress. Ich übernachte zwei Nächte im Hotel am Congress mit Frühstück. Rückreise am 11. November um 8 Uhr.';

/** Reise per Spracheingabe beschreiben: erkennen, prüfen, übernehmen */
export function SpracheDialog({ r, onClose, onUebernehmen, sofortStarten }: { r: Reise; onClose: () => void; onUebernehmen: (fn: (r: Reise) => Reise) => void; sofortStarten?: boolean }) {
  const { einstellungen: e } = useStore();
  const [text, setText] = useState('');
  const [zwischen, setZwischen] = useState('');
  const [hoert, setHoert] = useState(false);
  const [fehler, setFehler] = useState<string>();
  const [schritt, setSchritt] = useState<'eingabe' | 'pruefen'>('eingabe');
  const [laedt, setLaedt] = useState(false);
  const [erkannt, setErkannt] = useState<Erkannt>();
  const [orte, setOrte] = useState<Map<string, Ort>>(new Map());
  const [punkte, setPunkte] = useState<Punkt[]>([]);
  const [auswahl, setAuswahl] = useState<Set<PunktKey>>(new Set());
  const stopp = useRef<() => void>();
  const modus = sprachModus();

  const start = () => {
    setFehler(undefined);
    setHoert(true);
    stopp.current = starteSpracheingabe({
      text: (t) => setText((alt) => (alt.trim() ? alt.trim() + ' ' : '') + t),
      zwischen: setZwischen,
      ende: (f) => {
        setHoert(false);
        setZwischen('');
        if (f) setFehler(f);
      },
    });
  };
  const stop = () => {
    stopp.current?.();
    setHoert(false);
  };

  useEffect(() => {
    if (sofortStarten && modus) start();
    return () => stopp.current?.();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const auswerten = async () => {
    stop();
    setLaedt(true);
    try {
      const erk = analysiere(text, today());
      const o = await orteAufloesen(erk, e);
      const p = vorschau(erk, r, o, e);
      setErkannt(erk);
      setOrte(o);
      setPunkte(p);
      setAuswahl(new Set(p.filter((x) => x.vorgewaehlt).map((x) => x.key)));
      setSchritt('pruefen');
    } finally {
      setLaedt(false);
    }
  };

  const umschalten = (k: PunktKey) =>
    setAuswahl((a) => {
      const n = new Set(a);
      if (n.has(k)) n.delete(k);
      else n.add(k);
      return n;
    });

  return (
    <Modal
      titel={schritt === 'eingabe' ? 'Reise per Sprache erfassen' : 'Erkannte Angaben prüfen'}
      onClose={onClose}
      aktionen={
        schritt === 'eingabe' ? (
          <>
            <button type="button" className="btn" onClick={onClose}>
              Abbrechen
            </button>
            <button type="button" className="btn btn-primaer" disabled={!text.trim() || laedt} onClick={auswerten}>
              <Icon name="sparkle" /> {laedt ? 'Wird ausgewertet …' : 'Auswerten'}
            </button>
          </>
        ) : (
          <>
            <button type="button" className="btn" onClick={() => setSchritt('eingabe')}>
              <Icon name="back" /> Zurück
            </button>
            <button type="button" className="btn btn-primaer" disabled={!auswahl.size} onClick={() => erkannt && onUebernehmen((x) => wendeAn(x, erkannt, orte, auswahl, e))}>
              <Icon name="check" /> Übernehmen
            </button>
          </>
        )
      }
    >
      {schritt === 'eingabe' ? (
        <>
          <p className="muted">Erzählen Sie frei: wann, wohin, wozu, womit – auch mehrere Teilstrecken, Hotel und Rückreise. Die App füllt daraus die Felder vor; alles bleibt änderbar.</p>
          {modus ? (
            <div className="mikro">
              <button type="button" className={cx('mikro-btn', hoert && 'an')} onClick={hoert ? stop : start} aria-label={hoert ? 'Aufnahme beenden' : 'Sprechen'}>
                <Icon name={hoert ? 'stop' : 'mic'} size={30} />
              </button>
              <span className="mikro-text">{hoert ? (modus === 'web' ? 'Ich höre zu … tippen zum Beenden' : 'Bitte sprechen …') : text ? 'Tippen, um weiterzusprechen' : 'Tippen und losreden'}</span>
            </div>
          ) : (
            <Hinweis>Spracheingabe ist in diesem Browser nicht verfügbar. Nutzen Sie das Mikrofon Ihrer Tastatur (Diktierfunktion) im Textfeld.</Hinweis>
          )}
          {fehler && <Hinweis art="warn">{fehler}</Hinweis>}
          <div className="field">
            <label htmlFor="sprache-text">Ihre Beschreibung</label>
            <textarea id="sprache-text" rows={5} value={text + (zwischen ? (text ? ' ' : '') + zwischen : '')} onChange={(ev) => setText(ev.target.value)} placeholder={BEISPIEL} />
          </div>
          {!text && (
            <button type="button" className="link-btn" onClick={() => setText(BEISPIEL)}>
              <Icon name="edit" size={14} /> Beispiel einfügen
            </button>
          )}
          {!aktiverAnbieter(e) && <p className="klein-hinweis">Tipp: Mit aktivierten Adressvorschlägen (Einstellungen) erkennt die App auch das Land der genannten Orte.</p>}
        </>
      ) : punkte.length ? (
        <>
          <p className="muted">Gewünschte Angaben auswählen. Uhrzeiten der Ankunft und Beträge bitte anschließend ergänzen.</p>
          <ul className="erkannt-liste">
            {punkte.map((p) => (
              <li key={p.key}>
                <label className={cx('erkannt', auswahl.has(p.key) && 'an')}>
                  <input type="checkbox" checked={auswahl.has(p.key)} onChange={() => umschalten(p.key)} />
                  <span>
                    <small>{p.label}</small>
                    <strong>{p.wert}</strong>
                  </span>
                </label>
              </li>
            ))}
          </ul>
          {punkte.some((p) => !p.vorgewaehlt) && <p className="klein-hinweis">Nicht ausgewählte Angaben überschreiben bereits ausgefüllte Felder – deshalb sind sie abgewählt.</p>}
        </>
      ) : (
        <Hinweis art="warn">Aus dem Text ließen sich keine Angaben erkennen. Nennen Sie z. B. Datum, Ziel („nach …“), Anlass („zum …“) und Verkehrsmittel („mit dem Zug“).</Hinweis>
      )}
    </Modal>
  );
}
