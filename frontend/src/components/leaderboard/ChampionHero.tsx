import React from 'react';
import { useLanguage } from '../../contexts/LanguageContext';
import { useCountUp } from '../../hooks/useCountUp';
import { initialsOf } from '../../utils/initials';
import PositionChangeIndicator from '../prediction/PositionChangeIndicator';

/** The shape the hero needs, whatever the caller's own entry type is. */
export interface ChampionEntry {
  userId: number;
  userName: string;
  profilePictureUrl: string | null;
  score: number;
  seasonPosition?: number;
  previousSeasonPosition?: number;
}

interface ChampionHeroProps {
  /** Top three, already sorted. Fewer than three is fine. */
  entries: ChampionEntry[];
  mode: 'season' | 'race';
  /** Completed races so far; drives the "average per race" chip. */
  racesCompleted?: number;
  /** Everyone in the standings, not just the three shown here. */
  fieldSize?: number;
}

const Avatar: React.FC<{ entry: ChampionEntry; className: string }> = ({ entry, className }) => {
  if (entry.profilePictureUrl) {
    return (
      <img
        src={entry.profilePictureUrl}
        alt={entry.userName}
        className={`${className} champ-avatar`}
        loading="lazy"
      />
    );
  }
  // There is no placeholder image in public/, so a src fallback would render a
  // broken image. Initials always render.
  return (
    <div
      className={`${className} champ-avatar champ-avatar-initials`}
      role="img"
      aria-label={entry.userName}
    >
      {initialsOf(entry.userName)}
    </div>
  );
};

/** The number plus its unit in one element, so "53 points" reads as one phrase. */
const Score: React.FC<{ value: number; delayMs: number; className: string }> = ({
  value,
  delayMs,
  className,
}) => {
  const shown = useCountUp(value, delayMs);
  const { t } = useLanguage();

  return (
    <p className={className}>
      <span className="tnum">{shown}</span> <span className="champ-unit">{t('common.points')}</span>
    </p>
  );
};

/**
 * Written out in full rather than built with `champ-ring-${place}`: Tailwind only keeps a
 * component class it can find literally in the source, so the interpolated silver and bronze
 * rules were being stripped from the stylesheet and never rendered.
 */
const PLACE_CLASSES = {
  2: {
    runner: 'champ-runner champ-runner-2',
    ring: 'champ-ring champ-ring-2',
    score: 'champ-runner-score champ-runner-score-2',
  },
  3: {
    runner: 'champ-runner champ-runner-3',
    ring: 'champ-ring champ-ring-3',
    score: 'champ-runner-score champ-runner-score-3',
  },
} as const;

const RunnerUp: React.FC<{ entry: ChampionEntry; place: 2 | 3; mode: 'season' | 'race' }> = ({
  entry,
  place,
  mode,
}) => {
  const { t } = useLanguage();
  const classes = PLACE_CLASSES[place];

  return (
    <article className={classes.runner}>
      <div className={classes.ring}>
        <Avatar entry={entry} className="champ-avatar-sm" />
      </div>
      <div className="min-w-0">
        <p className="champ-place">{t(place === 2 ? 'leaderboard.second' : 'leaderboard.third')}</p>
        <h3 className="champ-runner-name truncate">{entry.userName}</h3>
        {mode === 'race' && (
          <PositionChangeIndicator
            currentPosition={entry.seasonPosition}
            previousPosition={entry.previousSeasonPosition}
            className="mt-1"
          />
        )}
      </div>
      <Score value={entry.score} delayMs={place === 2 ? 450 : 600} className={classes.score} />
    </article>
  );
};

const ChampionHero: React.FC<ChampionHeroProps> = ({
  entries,
  mode,
  racesCompleted = 0,
  fieldSize = 0,
}) => {
  const { t, language } = useLanguage();
  const [first, second, third] = entries;

  if (!first) {
    return null;
  }

  const chips: string[] = [];

  if (second) {
    chips.push(
      t('leaderboard.aheadOfSecond').replace('{points}', String(first.score - second.score))
    );
  }
  if (mode === 'season' && racesCompleted > 0) {
    const average = (first.score / racesCompleted).toFixed(1);
    chips.push(
      t('leaderboard.averagePerRace').replace(
        '{points}',
        language === 'nl' ? average.replace('.', ',') : average
      )
    );
  }
  if (mode === 'season' && racesCompleted > 0) {
    const key = racesCompleted === 1 ? 'leaderboard.raceCounted' : 'leaderboard.racesCounted';
    chips.push(t(key).replace('{count}', String(racesCompleted)));
  }
  if (fieldSize > 1) {
    chips.push(t('leaderboard.participants').replace('{count}', String(fieldSize)));
  }

  return (
    <div className="champ-grid" data-testid="champion-hero">
      <article className="champ-hero">
        <span className="champ-tag">
          <span aria-hidden="true">🏆</span>
          {t(mode === 'season' ? 'leaderboard.championLeader' : 'leaderboard.raceWinner')}
        </span>

        <div className="champ-hero-top">
          <div className="champ-ring champ-ring-1">
            <Avatar entry={first} className="champ-avatar-lg" />
          </div>
          <div className="min-w-0">
            <h2 className="champ-name truncate">{first.userName}</h2>
            <Score value={first.score} delayMs={300} className="champ-score" />
            <p className="champ-sub">
              {t(mode === 'season' ? 'leaderboard.pointsThisSeason' : 'leaderboard.pointsThisRace')}
            </p>
            {mode === 'race' && (
              <PositionChangeIndicator
                currentPosition={first.seasonPosition}
                previousPosition={first.previousSeasonPosition}
                className="mt-2"
              />
            )}
          </div>
        </div>

        {chips.length > 0 && (
          <div className="champ-chips">
            {chips.map((chip) => (
              <span key={chip} className="champ-chip">
                {chip}
              </span>
            ))}
          </div>
        )}
      </article>

      <div className="champ-side">
        {second && <RunnerUp entry={second} place={2} mode={mode} />}
        {third && <RunnerUp entry={third} place={3} mode={mode} />}
      </div>
    </div>
  );
};

export default ChampionHero;
