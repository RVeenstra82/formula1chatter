import React from 'react';
import type { PredictionResult } from '../../api/client';
import { useLanguage } from '../../contexts/LanguageContext';

interface ResultsPodiumProps {
  results: PredictionResult[];
}

type Step = 1 | 2 | 3;

/** "Max Verstappen" -> "MV", "Ayrton" -> "A". */
function initialsOf(name: string): string {
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('');
}

const stepConfig: Record<Step, { place: string; avatar: string; label: string }> = {
  1: { place: 'podium-1st', avatar: 'w-20 h-20 sm:w-24 sm:h-24', label: 'text-base sm:text-lg' },
  2: { place: 'podium-2nd', avatar: 'w-16 h-16 sm:w-20 sm:h-20', label: 'text-sm sm:text-base' },
  3: { place: 'podium-3rd', avatar: 'w-14 h-14 sm:w-16 sm:h-16', label: 'text-sm sm:text-base' },
};

const ResultsPodium: React.FC<ResultsPodiumProps> = ({ results }) => {
  const { t } = useLanguage();
  const topResults = results.slice(0, 3);

  const renderStep = (step: Step) => {
    const result = topResults[step - 1] ?? null;
    const { place, avatar, label } = stepConfig[step];

    return (
      <div className={`podium-place ${place}`}>
        {result && (
          <>
            <div className="podium-card">
              {step === 1 && (
                <div className="podium-crown" aria-hidden="true">
                  🏆
                </div>
              )}

              <div className="podium-avatar-ring">
                {result.profilePictureUrl ? (
                  <img
                    src={result.profilePictureUrl}
                    alt={result.userName}
                    className={`${avatar} profile-pic`}
                    loading="lazy"
                  />
                ) : (
                  // There is no placeholder image in public/, so a src fallback
                  // would render a broken image. Initials always render.
                  <div
                    className={`${avatar} profile-pic podium-initials`}
                    role="img"
                    aria-label={result.userName}
                  >
                    {initialsOf(result.userName)}
                  </div>
                )}
              </div>

              <div className={`font-bold text-white ${label} truncate max-w-[9rem]`}>
                {result.userName}
              </div>
              <div className="podium-score">
                {result.score}
                <span className="podium-score-unit">{t('common.points')}</span>
              </div>
            </div>

            <div className="podium-stand">
              <span className="podium-stand-number">{step}</span>
            </div>
          </>
        )}
      </div>
    );
  };

  return (
    <div className="my-12">
      <h2 className="text-2xl font-bold text-center mb-8 text-white uppercase tracking-f1">
        {t('results.predictionPodium')}
      </h2>

      {/* Visual order is 2 – 1 – 3 so the winner stands in the middle. */}
      <div className="podium relative">
        {renderStep(2)}
        {renderStep(1)}
        {renderStep(3)}
      </div>
    </div>
  );
};

export default ResultsPodium;
