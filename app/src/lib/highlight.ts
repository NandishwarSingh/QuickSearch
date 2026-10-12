/**
 * Where to highlight the typed words inside a name. Mirrors the engine's
 * tokenizer: a word matches at the start of the name or at a word start
 * (after punctuation, at a lower-to-upper change, or between letters and
 * digits). Words found by the substring scan are highlighted wherever they are.
 */
export type Span = { text: string; hit: boolean };

function isAlnum(c: string) {
  return /[\p{L}\p{N}]/u.test(c);
}

function wordStarts(name: string): number[] {
  const starts: number[] = [];
  for (let i = 0; i < name.length; i++) {
    const c = name[i];
    if (!isAlnum(c)) continue;
    if (i === 0) {
      starts.push(0);
      continue;
    }
    const p = name[i - 1];
    const next = name[i + 1] ?? "";
    const isUpper = (x: string) => x !== x.toLowerCase() && x === x.toUpperCase();
    const isLower = (x: string) => x !== x.toUpperCase() && x === x.toLowerCase();
    const isDigit = (x: string) => /\p{N}/u.test(x);
    if (!isAlnum(p) || (isLower(p) && isUpper(c)) || (isUpper(p) && isUpper(c) && isLower(next)) || isDigit(p) !== isDigit(c)) {
      starts.push(i);
    }
  }
  return starts;
}

export function highlight(name: string, terms: string[], anywhere: boolean): Span[] {
  if (terms.length === 0) return [{ text: name, hit: false }];
  const lower = name.toLowerCase();
  const marks = new Array<boolean>(name.length).fill(false);
  const starts = wordStarts(name);
  for (const term of terms) {
    let at = -1;
    if (lower.startsWith(term)) at = 0;
    else at = starts.find((s) => lower.startsWith(term, s)) ?? -1;
    if (at < 0 && anywhere && term.length >= 3) at = lower.indexOf(term);
    if (at >= 0) for (let i = at; i < at + term.length && i < name.length; i++) marks[i] = true;
  }
  const spans: Span[] = [];
  for (let i = 0; i < name.length; i++) {
    const last = spans[spans.length - 1];
    if (last && last.hit === marks[i]) last.text += name[i];
    else spans.push({ text: name[i], hit: marks[i] });
  }
  return spans;
}
