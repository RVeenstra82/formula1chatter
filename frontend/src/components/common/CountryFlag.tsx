// Type-only import from the index: erased at compile time, so it pulls in no flags.
import type { FlagComponent } from 'country-flag-icons/react/3x2';
import AE from 'country-flag-icons/react/3x2/AE';
import AR from 'country-flag-icons/react/3x2/AR';
import AT from 'country-flag-icons/react/3x2/AT';
import AU from 'country-flag-icons/react/3x2/AU';
import AZ from 'country-flag-icons/react/3x2/AZ';
import BE from 'country-flag-icons/react/3x2/BE';
import BH from 'country-flag-icons/react/3x2/BH';
import BR from 'country-flag-icons/react/3x2/BR';
import CA from 'country-flag-icons/react/3x2/CA';
import CH from 'country-flag-icons/react/3x2/CH';
import CN from 'country-flag-icons/react/3x2/CN';
import DE from 'country-flag-icons/react/3x2/DE';
import ES from 'country-flag-icons/react/3x2/ES';
import FR from 'country-flag-icons/react/3x2/FR';
import GB from 'country-flag-icons/react/3x2/GB';
import HU from 'country-flag-icons/react/3x2/HU';
import IN from 'country-flag-icons/react/3x2/IN';
import IT from 'country-flag-icons/react/3x2/IT';
import JP from 'country-flag-icons/react/3x2/JP';
import KR from 'country-flag-icons/react/3x2/KR';
import MA from 'country-flag-icons/react/3x2/MA';
import MC from 'country-flag-icons/react/3x2/MC';
import MX from 'country-flag-icons/react/3x2/MX';
import MY from 'country-flag-icons/react/3x2/MY';
import NL from 'country-flag-icons/react/3x2/NL';
import PT from 'country-flag-icons/react/3x2/PT';
import QA from 'country-flag-icons/react/3x2/QA';
import RU from 'country-flag-icons/react/3x2/RU';
import SA from 'country-flag-icons/react/3x2/SA';
import SE from 'country-flag-icons/react/3x2/SE';
import SG from 'country-flag-icons/react/3x2/SG';
import TR from 'country-flag-icons/react/3x2/TR';
import US from 'country-flag-icons/react/3x2/US';
import ZA from 'country-flag-icons/react/3x2/ZA';
import { getCountryCode } from '../../utils/countryFlags';

/**
 * Only the countries the F1 calendar visits. Imported one by one rather than
 * via the package index, so the bundle carries 34 flags and not 250.
 */
const FLAGS: Record<string, FlagComponent> = {
  AE,
  AR,
  AT,
  AU,
  AZ,
  BE,
  BH,
  BR,
  CA,
  CH,
  CN,
  DE,
  ES,
  FR,
  GB,
  HU,
  IN,
  IT,
  JP,
  KR,
  MA,
  MC,
  MX,
  MY,
  NL,
  PT,
  QA,
  RU,
  SA,
  SE,
  SG,
  TR,
  US,
  ZA,
};

interface CountryFlagProps {
  /** Country name as the race data provides it, e.g. "Australia" or "UK". */
  country: string | null | undefined;
  /** Tailwind size classes; keep the 3:2 ratio the SVGs are drawn at. */
  className?: string;
}

/**
 * Renders a country's flag as an SVG. Returns nothing for a country we have no
 * flag for, so callers can place it next to a label without reserving space.
 */
const CountryFlag: React.FC<CountryFlagProps> = ({ country, className = 'w-6 h-4' }) => {
  const code = getCountryCode(country);
  const Flag = code ? FLAGS[code] : undefined;

  if (!Flag || !country) return null;

  return (
    <Flag
      className={`${className} rounded-[2px] ring-1 ring-white/15 object-cover`}
      role="img"
      aria-label={country}
    />
  );
};

export default CountryFlag;
