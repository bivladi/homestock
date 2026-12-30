export const NOT_A_WHOLE_NUMBER = "Enter a whole number from 0 to 9999.";

/** Only digits: "2,5" and "1e3" are not whole numbers a person would mean. */
export function wholeNumber(text: string): number | undefined {
  return /^\d{1,4}$/.test(text.trim()) ? Number(text.trim()) : undefined;
}
