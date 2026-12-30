/** As the server compares names: case, spaces in a row and the way "é" is stored do not matter. */
export function comparable(text: string): string {
  return text.normalize("NFC").replace(/\s+/g, " ").trim().toLowerCase();
}
