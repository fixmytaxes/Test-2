import { useEffect, useRef, useState } from 'react';
import type { SteuerEinstellung } from '../types';
import { fmtEUR, fmtEURrund } from '../lib/money';
import { RECHTSFORMEN, type Ersparnis } from '../lib/steuer';
import { cx } from '../lib/util';
import { Icon } from './ui';

/** Kurzer „+ 12 €“-Effekt, wenn die Ersparnis steigt */
function useZuwachs(wert: number | undefined) {
  const vorher = useRef<number | undefined>(wert);
  const [pop, setPop] = useState<{ id: number; diff: number } | null>(null);
  useEffect(() => {
    const alt = vorher.current;
    vorher.current = wert;
    if (alt === undefined || wert === undefined) return;
    const diff = wert - alt;
    if (diff >= 50) {
      const id = Date.now();
      setPop({ id, diff });
      const t = window.setTimeout(() => setPop((p) => (p?.id === id ? null : p)), 1700);
      return () => window.clearTimeout(t);
    }
  }, [wert]);
  return pop;
}

/** Kompakte Anzeige für die Leiste unten im Editor */
export function ErsparnisPille({ ersparnis, steuer }: { ersparnis: Ersparnis | null; steuer: SteuerEinstellung }) {
  const pop = useZuwachs(ersparnis?.steuerCent);
  if (!steuer.rechtsform) {
    return (
      <a className="ersparnis-pille leer" href="#/einstellungen">
        <Icon name="spar" size={20} />
        <span>
          <small>Steuerersparnis</small>
          <strong>Rechtsform wählen</strong>
        </span>
      </a>
    );
  }
  if (!ersparnis) return null;
  return (
    <div className={cx('ersparnis-pille', ersparnis.steuerCent > 0 && 'aktiv')} title={`Geschätzt: ${ersparnis.satz} % Steuern auf ${fmtEUR(ersparnis.basisCent)} abziehbare Kosten${ersparnis.vorsteuerCent ? ` zzgl. ${fmtEUR(ersparnis.vorsteuerCent)} Vorsteuer` : ''}`}>
      <Icon name="spar" size={20} />
      <span>
        <small>Steuern gespart ca.</small>
        <strong>{fmtEURrund(ersparnis.steuerCent)}</strong>
      </span>
      {pop && (
        <b key={pop.id} className="ersparnis-pop" aria-hidden="true">
          + {fmtEURrund(pop.diff)}
        </b>
      )}
    </div>
  );
}

/** Karte in der Zusammenfassung */
export function ErsparnisKarte({ ersparnis, steuer }: { ersparnis: Ersparnis | null; steuer: SteuerEinstellung }) {
  const pop = useZuwachs(ersparnis?.steuerCent);
  if (!steuer.anzeigen) return null;
  if (!steuer.rechtsform || !ersparnis) {
    return (
      <a className="ersparnis-karte leer" href="#/einstellungen">
        <Icon name="spar" size={26} />
        <span>
          <strong>Wie viel Steuern spart diese Reise?</strong>
          <small>Rechtsform in den Einstellungen wählen – dann zeigt die App Ihre geschätzte Ersparnis.</small>
        </span>
      </a>
    );
  }
  const rf = RECHTSFORMEN[steuer.rechtsform];
  return (
    <div className={cx('ersparnis-karte', ersparnis.gesamtCent > 0 && 'aktiv')}>
      <Icon name="spar" size={28} />
      <span>
        <small>Geschätzte Steuerersparnis</small>
        <strong className="ersparnis-betrag">
          {fmtEURrund(ersparnis.steuerCent)}
          {pop && (
            <b key={pop.id} className="ersparnis-pop" aria-hidden="true">
              + {fmtEURrund(pop.diff)}
            </b>
          )}
        </strong>
        <small>
          {ersparnis.satz.toLocaleString('de-DE')} % ({rf.kurz}) auf {fmtEUR(ersparnis.basisCent)} abziehbare Kosten
        </small>
        {ersparnis.vorsteuerCent > 0 && (
          <small className="ersparnis-vst">
            <Icon name="plus" size={12} /> {fmtEUR(ersparnis.vorsteuerCent)} Vorsteuer zurück vom Finanzamt
          </small>
        )}
      </span>
    </div>
  );
}
