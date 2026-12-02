// Mikrofon-Eingabe: im Browser über die Web Speech API (Chrome, Edge, Safari), in der Android-App über die
// Spracherkennung des Systems. Ohne Unterstützung bleibt das Textfeld – dort hilft die Diktierfunktion der Tastatur.
import { android } from './plattform';

/* eslint-disable @typescript-eslint/no-explicit-any */
declare global {
  interface Window {
    SpeechRecognition?: any;
    webkitSpeechRecognition?: any;
    __reisekostenSprache?: (text: string | null, fehler?: string) => void;
  }
}

export type SprachModus = 'android' | 'web' | null;

export function sprachModus(): SprachModus {
  if (android()?.startSpeech) return 'android';
  if (typeof window !== 'undefined' && (window.SpeechRecognition || window.webkitSpeechRecognition)) return 'web';
  return null;
}

export interface SprachHandler {
  /** endgültig erkannter Text (wird angehängt) */
  text: (t: string) => void;
  /** vorläufiger Text während des Sprechens */
  zwischen: (t: string) => void;
  ende: (fehler?: string) => void;
}

const FEHLER: Record<string, string> = {
  'not-allowed': 'Kein Zugriff auf das Mikrofon – bitte in den Einstellungen des Browsers erlauben.',
  'service-not-allowed': 'Die Spracherkennung ist in diesem Browser nicht freigegeben.',
  'no-speech': 'Es wurde keine Sprache erkannt. Bitte erneut versuchen.',
  network: 'Die Spracherkennung benötigt eine Internetverbindung.',
  'audio-capture': 'Kein Mikrofon gefunden.',
};

/** Startet die Erkennung; Rückgabe beendet sie */
export function starteSpracheingabe(h: SprachHandler): () => void {
  const modus = sprachModus();
  if (modus === 'android') {
    window.__reisekostenSprache = (text, fehler) => {
      if (text) h.text(text);
      h.ende(fehler || undefined);
    };
    android()!.startSpeech!();
    return () => {};
  }
  if (modus === 'web') {
    const C = window.SpeechRecognition || window.webkitSpeechRecognition;
    const r = new C();
    r.lang = 'de-DE';
    r.continuous = true;
    r.interimResults = true;
    r.maxAlternatives = 1;
    let fehler: string | undefined;
    r.onresult = (ev: any) => {
      let zwischen = '';
      for (let i = ev.resultIndex; i < ev.results.length; i++) {
        const res = ev.results[i];
        if (res.isFinal) h.text(res[0].transcript.trim());
        else zwischen += res[0].transcript;
      }
      h.zwischen(zwischen);
    };
    r.onerror = (ev: any) => {
      if (ev.error !== 'aborted') fehler = FEHLER[ev.error] ?? `Spracherkennung: ${ev.error}`;
    };
    r.onend = () => h.ende(fehler);
    try {
      r.start();
    } catch (err) {
      h.ende((err as Error).message);
    }
    return () => {
      try {
        r.stop();
      } catch {
        /* bereits beendet */
      }
    };
  }
  h.ende('Spracheingabe wird hier nicht unterstützt – bitte die Diktierfunktion der Tastatur verwenden.');
  return () => {};
}
/* eslint-enable @typescript-eslint/no-explicit-any */
