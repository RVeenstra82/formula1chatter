import React from 'react';
import { Link } from 'react-router-dom';
import type { Race } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import { formatDateLocalized, hasRaceStarted } from '../../utils/timeUtils';
import CountryFlag from '../common/CountryFlag';

interface UpcomingRacesPanelProps {
  races: Race[];
}

/** Short list of the races coming up, each one click away from its prediction form. */
const UpcomingRacesPanel: React.FC<UpcomingRacesPanelProps> = ({ races }) => {
  const { t, language } = useLanguage();

  if (races.length === 0) {
    return <p className="text-sm text-slate-400 font-body">{t('races.noUpcomingScheduled')}</p>;
  }

  return (
    <ul className="divide-y divide-f1-border/60">
      {races.map((race) => {
        const started = hasRaceStarted(race.date, race.time);

        return (
          <li key={race.id} className="flex items-center gap-3 py-2">
            <span className="text-[11px] font-bold text-slate-500 tnum w-6 flex-shrink-0">
              R{race.round}
            </span>
            <span className="w-6 flex-shrink-0">
              <CountryFlag country={race.country} className="w-6 h-4" />
            </span>
            <span className="text-sm text-slate-300 font-body truncate flex-1 min-w-0">
              {race.raceName}
            </span>
            <span className="text-xs text-slate-500 font-body flex-shrink-0 hidden sm:inline">
              {formatDateLocalized(race.date, 'd MMM', language)}
            </span>
            <Link
              to={started ? `/races/${race.id}` : `/races/${race.id}/predict`}
              className="inline-flex items-center text-xs uppercase tracking-f1 font-semibold text-slate-400 hover:text-f1-red transition-colors flex-shrink-0"
            >
              {started ? t('races.details') : t('prediction.open')}
            </Link>
          </li>
        );
      })}
    </ul>
  );
};

export default UpcomingRacesPanel;
