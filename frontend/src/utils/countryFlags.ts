/**
 * Maps the country names returned by the Jolpica API to ISO 3166-1 alpha-2 codes,
 * so we can render a flag next to a race.
 *
 * Jolpica returns the circuit location country, which is mostly the plain English
 * country name but uses a few shorthands ("UK", "USA", "UAE").
 */
const COUNTRY_CODES: Record<string, string> = {
  argentina: 'AR',
  australia: 'AU',
  austria: 'AT',
  azerbaijan: 'AZ',
  bahrain: 'BH',
  belgium: 'BE',
  brazil: 'BR',
  canada: 'CA',
  china: 'CN',
  france: 'FR',
  germany: 'DE',
  hungary: 'HU',
  india: 'IN',
  italy: 'IT',
  japan: 'JP',
  korea: 'KR',
  'south korea': 'KR',
  malaysia: 'MY',
  mexico: 'MX',
  monaco: 'MC',
  morocco: 'MA',
  netherlands: 'NL',
  portugal: 'PT',
  qatar: 'QA',
  russia: 'RU',
  'saudi arabia': 'SA',
  singapore: 'SG',
  'south africa': 'ZA',
  spain: 'ES',
  sweden: 'SE',
  switzerland: 'CH',
  turkey: 'TR',
  uae: 'AE',
  'united arab emirates': 'AE',
  uk: 'GB',
  'united kingdom': 'GB',
  'great britain': 'GB',
  england: 'GB',
  usa: 'US',
  'united states': 'US',
  'united states of america': 'US',
};

/** Returns the ISO alpha-2 code for a race country, or null when unknown. */
export const getCountryCode = (country: string | null | undefined): string | null => {
  if (!country) return null;
  return COUNTRY_CODES[country.trim().toLowerCase()] ?? null;
};

/**
 * Returns the flag emoji for a race country, or null when unknown.
 * Built from regional indicator symbols: 'NL' -> 🇳🇱
 */
export const getCountryFlag = (country: string | null | undefined): string | null => {
  const code = getCountryCode(country);
  if (!code) return null;
  return String.fromCodePoint(
    ...code.split('').map((char) => 0x1f1e6 + char.charCodeAt(0) - 'A'.charCodeAt(0))
  );
};
