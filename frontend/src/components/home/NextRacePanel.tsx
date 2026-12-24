import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import type { Race } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';
import {
  calculateTimeRemaining,
  formatDateLocalized,
  formatTimeLocalized,
  hasRaceStarted,
  isLessThanOneHour,
} from '../../utils/timeUtils';
import { getCountryFlag } from '../../utils/countryFlags';

interface NextRacePanelProps {
  race: Race;
}

/**
 * Compact "next Grand Prix" panel: where, when, and how long you still have to predict.
 */
const NextRacePanel: React.FC<NextRacePanelProps> = ({ race }) => {
  const { t, language } = useLanguage();
  const [timeRemaining, setTimeRemaining] = useState('');

  const started = hasRaceStarted(race.date, race.time);
  const urgent = isLessThanOneHour(race.date, race.time);
  const flag = getCountryFlag(race.country);
  const timeFormat = language === 'nl' ? 'HH:mm' : 'h:mm a';

  useEffect(() => {
    if (started) return;
    const update = () => setTimeRemaining(calculateTimeRemaining(race.date, race.time, language));
    update();
    const interval = setInterval(update, 60000);
    return () => clearInterval(interval);
  }, [race.date, race.time, language, started]);

  return (
    <div className="card-carbon">
      <div className="flex items-start gap-3">
        {flag && (
          <span className="text-3xl leading-none mt-0.5" aria-hidden="true">
            {flag}
          </span>
        )}
        <div className="min-w-0 flex-1">
          <h3 className="text-lg font-bold text-white uppercase tracking-f1 leading-tight">
            {race.raceName}
          </h3>
          <p className="text-sm text-slate-400 font-body truncate">
            {race.circuitName} · {race.locality}
          </p>
        </div>
        <span className="text-xs font-semibold text-slate-500 uppercase tracking-f1 flex-shrink-0">
          R{race.round}
        </span>
      </div>

      <dl className="mt-4 grid grid-cols-2 gap-3 border-t border-f1-border pt-3">
        <div>
          <dt className="text-[11px] uppercase tracking-f1 text-slate-500">{t('races.date')}</dt>
          <dd className="text-sm text-white font-body">
            {formatDateLocalized(race.date, 'EEE d MMM', language)}
          </dd>
        </div>
        <div>
          <dt className="text-[11px] uppercase tracking-f1 text-slate-500">
            {t('races.time')} <span className="normal-case">({t('races.localTime')})</span>
          </dt>
          <dd className="text-sm text-white font-body tnum">
            {race.time ? formatTimeLocalized(race.time, timeFormat, language) : t('common.tba')}
          </dd>
        </div>
      </dl>

      {race.isSprintWeekend && (
        <div className="mt-3">
          <span className="badge-green">{t('races.sprintWeekend')}</span>
        </div>
      )}

      {!started && timeRemaining && (
        <div
          className={`mt-3 rounded border px-3 py-2 text-sm ${
            urgent
              ? 'border-f1-red/50 bg-f1-red/10 text-red-300'
              : 'border-f1-border bg-f1-surface-elevated text-slate-300'
          }`}
        >
          <span className="text-[11px] uppercase tracking-f1 text-slate-500 block">
            {t('races.timeRemaining')}
          </span>
          <span className="font-semibold">{timeRemaining}</span>
        </div>
      )}

      <Link
        to={`/races/${race.id}`}
        className="mt-3 inline-block text-sm text-slate-400 hover:text-f1-red transition-colors font-body"
      >
        {t('home.weekendSchedule')} →
      </Link>
    </div>
  );
};

export default NextRacePanel;
